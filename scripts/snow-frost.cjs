// A small, repeatable cutout mask leaves the roofing visible beneath the first dusting.
const zlib=require('zlib');
module.exports=function snowFrost(){
  function crc(bytes){let n=0xffffffff;for(const b of bytes){n^=b;for(let i=0;i<8;i++)n=(n>>>1)^((n&1)?0xedb88320:0);}return (n^0xffffffff)>>>0;}
  function chunk(type,data){const body=Buffer.concat([Buffer.from(type),data]),out=Buffer.alloc(body.length+8);out.writeUInt32BE(data.length);body.copy(out,4);out.writeUInt32BE(crc(body),out.length-4);return out;}
  const pixels=Buffer.alloc(32*(1+32*4));
  for(let z=0;z<32;z++)for(let x=0;x<32;x++){let n=Math.imul(x+1,374761393)^Math.imul(z+17,668265263);n=Math.imul(n^(n>>>13),1274126177)>>>0;const p=z*129+1+x*4,shade=235+(n%16);pixels[p]=shade;pixels[p+1]=shade+2;pixels[p+2]=Math.min(255,shade+8);pixels[p+3]=(n%100)<43?255:0;}
  const header=Buffer.alloc(13);header.writeUInt32BE(32,0);header.writeUInt32BE(32,4);header[8]=8;header[9]=6;
  return Buffer.concat([Buffer.from([137,80,78,71,13,10,26,10]),chunk('IHDR',header),chunk('IDAT',zlib.deflateSync(pixels)),chunk('IEND',Buffer.alloc(0))]);
};
