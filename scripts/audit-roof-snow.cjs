// Read-only ownership audit. Run after a disposable runtime has saved and stopped.
const fs=require('fs'),path=require('path'),nbt=require('./fixture-nbt.cjs');
const world=process.argv[2];if(!world)throw Error('Pass a saved world folder');
const level=nbt.read(path.join(world,'level.dat'));
const ids=new Map(level.v.FML.v.Registries.v['minecraft:blocks'].v.ids.v.items.map(x=>[x.V.v,x.K.v]));
const chunks=new Map(),owners=new Map(),helpers=[];let indexed=0;
const nibble=(bytes,i)=>(bytes[i>>1]>>((i&1)*4))&15;
function addOwner(p,level,mask,cx,cz){
  if((p.x>>4)!==cx||(p.z>>4)!==cz||p.y<0||p.y>255||level<1||level>9||mask<0||mask>7)throw Error('Invalid snow owner');
  const key=[p.x,p.y,p.z].join(',');
  if(owners.has(key))throw Error('Duplicate snow owner');
  owners.set(key,{p,mask,level});
}
function readOwners(snow,cx,cz){
  const index=snow.index.v;
  if(index.length>65536||new Set(index).size!==index.length||index.some(v=>v<0||v>65535))throw Error('Invalid roof index');
  indexed+=index.length;
  if(snow.version.v===1){
    for(const a of snow.snow.v.items){
      if(!a.surface.v.length)throw Error('Missing snow surface');
      addOwner(nbt.pos(a.pos.v),a.level.v,a.mask.v,cx,cz);
    }
    return;
  }
  if(snow.version.v!==2)throw Error('Unknown snow version');
  const shapes=snow.shapes.v,records=snow.records.v;
  let count=0;
  for(let at=0;at<shapes.length;){
    const length=shapes.readUInt16BE(at);at+=2;
    if(!length||length>4096||at+length>shapes.length)throw Error('Invalid snow surface length');
    const end=at+length;
    while(at<end){
      const vertices=shapes[at++];
      if(vertices<3||vertices>16||at+3*vertices>end)throw Error('Invalid snow face');
      for(let i=0;i<3*vertices;i++)if(shapes[at++]>32)throw Error('Invalid snow vertex');
    }
    count++;
  }
  if(records.length%3||records.length/3>index.length||count>records.length/3)throw Error('Invalid snow records');
  let previous=-1;
  for(let at=0;at<records.length;at+=3){
    const packed=records[at],ordinal=packed&65535,age=records[at+1],shape=records[at+2];
    if(ordinal<=previous||ordinal>=index.length||shape<0||shape>=count||age<0||age>2400000||(packed>>>27)>24)throw Error('Invalid snow record');
    const local=index[ordinal],p={x:cx*16+(local&15),y:local>>>8,z:cz*16+((local>>>4)&15)};
    addOwner(p,(packed>>>16)&15,(packed>>>20)&7,cx,cz);
    previous=ordinal;
  }
}
for(const file of fs.readdirSync(path.join(world,'region')).filter(x=>x.endsWith('.mca')))for(const root of nbt.region(path.join(world,'region',file))){
  const l=root.v.Level.v;chunks.set(l.xPos.v+','+l.zPos.v,l);
  const snow=root.v.ironagearchitecture_roof_snow?.v;
  if(snow)readOwners(snow,l.xPos.v,l.zPos.v);
  for(const s of l.Sections.v.items)for(let i=0;i<4096;i++){const id=s.Blocks.v[i]+(s.Add?nibble(s.Add.v,i)*256:0);if(ids.get(id)!=='ironagearchitecture:roof_snow')continue;const p={x:l.xPos.v*16+(i&15),y:s.Y.v*16+(i>>8),z:l.zPos.v*16+((i>>4)&15)};if(nibble(s.Data.v,i)!==0)throw Error('Noncanonical snow metadata');helpers.push(p);}
}
function block(p){const c=chunks.get((p.x>>4)+','+(p.z>>4));const s=c?.Sections.v.items.find(s=>s.Y.v===(p.y>>4));if(!s)return 'minecraft:air';const i=((p.y&15)<<8)|((p.z&15)<<4)|(p.x&15),id=s.Blocks.v[i]+(s.Add?nibble(s.Add.v,i)*256:0);return ids.get(id)||'unknown';}
let orphanHelpers=0,missingOwners=0;
for(const p of helpers){let found=false;for(let dy=-1;dy<=1;dy++){const owner=owners.get([p.x,p.y-dy,p.z].join(','));if(owner&&(owner.mask&(1<<(dy+1))))found=true;}if(!found)orphanHelpers++;}
for(const {p}of owners.values()){const name=block(p);if(!name.startsWith('ironagearchitecture:')||name==='ironagearchitecture:roof_snow')missingOwners++;}
const result={passed:orphanHelpers===0&&missingOwners===0,chunks:chunks.size,indexedRoofCells:indexed,snowOwners:owners.size,helpers:helpers.length,orphanHelpers,missingOwners};
console.log(JSON.stringify(result,null,2));if(!result.passed)process.exitCode=1;
