// Read both roof chunk representations and compare every named NBT field.
const nbt=require('./fixture-nbt.cjs');

function cells(chunk) {
  const packed=chunk.v.ironagearchitecture_roof_cells;
  const legacy=chunk.v.ironagearchitecture_roof_cells_v1;
  if(!packed) return legacy?.v.items||[];
  if(legacy || packed.t!==7) throw Error('Ambiguous roof chunk');
  const bytes=packed.v;
  if(bytes.length<5 || (bytes[0]!==2&&bytes[0]!==3)) throw Error('Unsupported packed roof version');
  const count=bytes.readInt32BE(1), result=[];
  if(count<0 || count>65536) throw Error('Invalid roof cell count');
  if(bytes[0]===3) return readTyped(bytes,count,chunk.v.Level.v);
  let cursor=5;
  for(let i=0;i<count;i++) {
    const size=bytes.readInt32BE(cursor);
    cursor+=4;
    if(size<=0 || size>1048576 || cursor+size>bytes.length) throw Error('Invalid roof cell size');
    const record=nbt.decode(bytes.subarray(cursor,cursor+size));
    if(record.t!==10 || record.v.pos?.t!==4 || record.v.delete) throw Error('Invalid roof cell descriptor');
    result.push(record.v);
    cursor+=size;
  }
  if(cursor!==bytes.length) throw Error('Trailing packed roof data');
  return result;
}

function readTyped(bytes,count,level) {
  let at=5;
  function take(n){if(n<0||at+n>bytes.length)throw Error('Truncated roof descriptor');const from=at;at+=n;return from;}
  const unsigned=()=>bytes.readUInt8(take(1)),signed=()=>bytes.readInt8(take(1));
  const short=()=>bytes.readUInt16BE(take(2)),int=()=>bytes.readInt32BE(take(4)),long=()=>bytes.readBigInt64BE(take(8));
  // DataOutput.writeUTF writes UTF-16 code units in modified UTF-8, including two bytes for NUL.
  function string(){
    const length=short(),start=take(length),end=start+length;let result='';
    for(let i=start;i<end;){
      const a=bytes[i++];
      if(a<128) result+=String.fromCharCode(a);
      else if((a&224)===192&&i<end) result+=String.fromCharCode(((a&31)<<6)|(bytes[i++]&63));
      else if((a&240)===224&&i+1<end) result+=String.fromCharCode(((a&15)<<12)|((bytes[i++]&63)<<6)|(bytes[i++]&63));
      else throw Error('Invalid roof ID');
    }
    return result;
  }
  function ints(limit){const n=short();if(n>limit||n%8)throw Error('Invalid roof geometry');return nbt.tag(11,Array.from({length:n},int));}
  function list(items){return nbt.tag(9,{of:items.length?10:0,items});}
  const cx=int(),cz=int();
  if(cx!==level.xPos.v||cz!==level.zPos.v)throw Error('Roof descriptor chunk mismatch');
  const records=[];
  for(let i=0;i<count;i++){
    const local=short();
    const record={pos:nbt.tag(4,nbt.packed(cx*16+(local&15),local>>>8,cz*16+((local>>>4)&15))),
      planMost:nbt.tag(4,long()),planLeast:nbt.tag(4,long()),owner:nbt.tag(4,long())};
    const designed=unsigned();
    if(!designed){record.timber=ints(512);record.skin=ints(256);}
    else if(designed===1){
      const np=unsigned(),parts=[],windows=[];
      if(np>48)throw Error('Invalid roof part count');
      for(let j=0;j<np;j++) parts.push({id:nbt.tag(8,string()),root:nbt.tag(4,long()),kind:nbt.tag(3,unsigned()),
        material:nbt.tag(3,unsigned()),facing:nbt.tag(1,unsigned()),data:ints(2048)});
      const nw=unsigned();
      if(nw>8)throw Error('Invalid roof window count');
      for(let j=0;j<nw;j++){
        const id=string(),owner=long();
        const w=[signed(),signed(),signed(),signed(),unsigned(),unsigned(),unsigned(),unsigned()],flags=unsigned(),rise=unsigned();
        for(let bit=0;bit<4;bit++)w.push((flags>>>bit)&1);
        windows.push({id:nbt.tag(8,id),owner:nbt.tag(4,owner),rise:nbt.tag(3,rise),w:nbt.tag(11,w)});
      }
      record.version=nbt.tag(3,2);record.parts=list(parts);record.windows=list(windows);
    }else throw Error('Invalid typed roof record');
    records.push(record);
  }
  if(at!==bytes.length)throw Error('Trailing typed roof data');
  return records;
}

// Compound names are unordered in NBT. List positions, numeric types and all values are significant.
function ordered(type,value) {
  if(type===10) return Object.fromEntries(Object.keys(value).sort().map(key=>{
    const field=value[key];
    return [key,{t:field.t,v:ordered(field.t,field.v)}];
  }));
  if(type===9) return {of:value.of,items:value.items.map(item=>ordered(value.of,item))};
  return value;
}

module.exports={cells,signature:cell=>nbt.encode({name:'',t:10,v:ordered(10,cell)}).toString('base64')};
