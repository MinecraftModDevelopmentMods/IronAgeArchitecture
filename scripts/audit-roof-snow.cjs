// Read-only ownership audit. Run after a disposable runtime has saved and stopped.
const fs=require('fs'),path=require('path'),nbt=require('./fixture-nbt.cjs');
const world=process.argv[2];if(!world)throw Error('Pass a saved world folder');
const level=nbt.read(path.join(world,'level.dat'));
const ids=new Map(level.v.FML.v.Registries.v['minecraft:blocks'].v.ids.v.items.map(x=>[x.V.v,x.K.v]));
const chunks=new Map(),owners=new Map(),helpers=[];let indexed=0;
const nibble=(bytes,i)=>(bytes[i>>1]>>((i&1)*4))&15;
for(const file of fs.readdirSync(path.join(world,'region')).filter(x=>x.endsWith('.mca')))for(const root of nbt.region(path.join(world,'region',file))){
  const l=root.v.Level.v;chunks.set(l.xPos.v+','+l.zPos.v,l);
  const snow=root.v.ironagearchitecture_roof_snow?.v;
  if(snow){if(snow.version.v!==1)throw Error('Unknown snow version');indexed+=snow.index?.v.length||0;for(const a of snow.snow?.v.items||[]){const p=nbt.pos(a.pos.v);if((p.x>>4)!==l.xPos.v||(p.z>>4)!==l.zPos.v||a.level.v<1||a.level.v>9||a.mask.v<0||a.mask.v>7||!a.surface.v.length)throw Error('Invalid snow owner');owners.set([p.x,p.y,p.z].join(','),{p,mask:a.mask.v,level:a.level.v});}}
  for(const s of l.Sections.v.items)for(let i=0;i<4096;i++){const id=s.Blocks.v[i]+(s.Add?nibble(s.Add.v,i)*256:0);if(ids.get(id)!=='ironagearchitecture:roof_snow')continue;const p={x:l.xPos.v*16+(i&15),y:s.Y.v*16+(i>>8),z:l.zPos.v*16+((i>>4)&15)};if(nibble(s.Data.v,i)!==0)throw Error('Noncanonical snow metadata');helpers.push(p);}
}
function block(p){const c=chunks.get((p.x>>4)+','+(p.z>>4));const s=c?.Sections.v.items.find(s=>s.Y.v===(p.y>>4));if(!s)return 'minecraft:air';const i=((p.y&15)<<8)|((p.z&15)<<4)|(p.x&15),id=s.Blocks.v[i]+(s.Add?nibble(s.Add.v,i)*256:0);return ids.get(id)||'unknown';}
let orphanHelpers=0,missingOwners=0;
for(const p of helpers){let found=false;for(let dy=-1;dy<=1;dy++){const owner=owners.get([p.x,p.y-dy,p.z].join(','));if(owner&&(owner.mask&(1<<(dy+1))))found=true;}if(!found)orphanHelpers++;}
for(const {p}of owners.values()){const name=block(p);if(!name.startsWith('ironagearchitecture:')||name==='ironagearchitecture:roof_snow')missingOwners++;}
const result={passed:orphanHelpers===0&&missingOwners===0,chunks:chunks.size,indexedRoofCells:indexed,snowOwners:owners.size,helpers:helpers.length,orphanHelpers,missingOwners};
console.log(JSON.stringify(result,null,2));if(!result.passed)process.exitCode=1;
