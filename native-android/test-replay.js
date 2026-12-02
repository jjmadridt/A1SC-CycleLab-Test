// Host-side verification of the actual bundled JavaScript GPS/replay code.
const fs=require('fs'),vm=require('vm'),assert=require('assert');
const s=fs.readFileSync(__dirname+'/app/src/main/assets/index.html','utf8');
const cut=(a,b)=>s.slice(s.indexOf(a),s.indexOf(b,s.indexOf(a)));
const setup=`const elements={};const $=id=>elements[id]??=( {textContent:'',classList:{toggle(){}}} );const rideText=(en,es)=>en;function render(){}function renderHistory(){}const rideIsActive=()=>state==='riding'||state==='paused';`;
const code=setup+cut('let units="metric";','function validDraft(')+cut('function saveRide(){','function escapeXml(')+cut('function haversine(','function render(){')+cut('function clearMotion(){','function scheduleGPSRetry(){')+cut('let nativeSeq=0,','$("trainLabHome").onclick=');
let data=new Map(),fail=false,ackFail=false,ackCount=0,ride=null,events=[];
const bridge={status:()=>JSON.stringify({ride,health:'tracking',permitted:true}),events:(id,seq)=>JSON.stringify(events.filter(e=>e.seq>seq).slice(0,500)),ack:id=>{if(ackFail)return 'fail';assert.equal(id,ride.id);ride=null;ackCount++;return'ok';}};
function context(){return vm.createContext({MoveNative:bridge,localStorage:{getItem:k=>data.get(k)??null,setItem:(k,v)=>{if(fail)throw Error('full');data.set(k,v);}},console});}
function run(c,expr){return vm.runInContext(expr,c);}
function sample(t,i){return {timestamp:t,coords:{latitude:32+i*.00008,longitude:-117,accuracy:4,speed:8.9,altitude:10,altitudeAccuracy:3}};}
const base=Date.now()-800000;
ride={id:'test-a',start:base,state:'riding',end:0};
for(let i=0;i<601;i++)events.push({seq:i+1,kind:'fix',payload:sample(base+i*1000,i)});
let c=context();run(c,code);assert(run(c,'nativeSync()'));assert.equal(run(c,'nativeSamples'),601);assert(run(c,'distanceM')>5000);assert(run(c,'ridingMs')>590000);const d=run(c,'distanceM');assert(run(c,'nativeSync()'));assert.equal(run(c,'distanceM'),d);console.log('PASS: 601 historical fixes, multi-batch replay, no duplicate accumulation');
let reload=context();run(reload,code);assert(run(reload,'nativeSync()'));assert.equal(run(reload,'distanceM'),d);console.log('PASS: reconstruction after WebView recreation');
// True GPS gap: do not invent distance/time across missing fixes.
events.push({seq:602,kind:'fix',payload:sample(base+630000,630)});assert(run(reload,'nativeSync()'));assert.equal(run(reload,'distanceM'),d);assert.equal(run(reload,'nativeMaxGap'),30000);assert(run(reload,'route.at(-1).break'));console.log('PASS: true signal gap preserved, diagnostic interval recorded');
events.push({seq:603,kind:'paused',payload:{}},{seq:604,kind:'riding',payload:{}},{seq:605,kind:'fix',payload:sample(base+650000,650)});assert(run(reload,'nativeSync()'));assert.equal(run(reload,'distanceM'),d);console.log('PASS: manual pause/resume boundary');
ride={...ride,state:'finished',end:base+651000};events.push({seq:606,kind:'finished',payload:{}});fail=true;assert(!run(reload,'nativeSync()'));assert(ride);assert.equal(ackCount,0);fail=false;ackFail=true;assert(!run(reload,'nativeSync()'));assert(ride);assert.equal(JSON.parse(data.get('a1sc_move_rides_v1')).length,1);ackFail=false;assert(run(reload,'nativeSync()'));assert.equal(ride,null);assert.equal(JSON.parse(data.get('a1sc_move_rides_v1')).length,1);assert.equal(ackCount,1);console.log('PASS: finish, storage failure, acknowledgement retry, duplicate prevention');
