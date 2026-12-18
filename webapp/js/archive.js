'use strict';

(() => {
  const encoder = new TextEncoder();
  const maxBytes = 512 * 1024 * 1024;
  const crcTable = Uint32Array.from({length:256}, (_,value) => {
    for (let i=0;i<8;i++) value = value & 1 ? 0xedb88320 ^ value>>>1 : value>>>1;
    return value;
  });

  async function crc32(blob) {
    let crc=0xffffffff;
    const reader=blob.stream().getReader();
    try {
      for (;;) {
        const {done,value}=await reader.read();
        if (done) return (crc ^ 0xffffffff) >>> 0;
        for (const byte of value) crc=crc>>>8 ^ crcTable[(crc^byte)&255];
      }
    } finally { reader.releaseLock(); }
  }

  function header(fields) {
    const length=fields.reduce((n,[width])=>n+width,0);
    const buffer=new ArrayBuffer(length);
    const view=new DataView(buffer);
    let cursor=0;
    for (const [width,value] of fields) {
      if (width===2) view.setUint16(cursor,value,true);
      else view.setUint32(cursor,value,true);
      cursor+=width;
    }
    return buffer;
  }

  async function zip(entries) {
    if (!entries.length) throw Error('没有可以打包的文件');
    if (entries.length>1000 || entries.reduce((size,item)=>size+item.blob.size,0)>maxBytes)
      throw Error('ZIP 最多 1000 个文件、512 MiB，请分批下载');
    const parts=[], directory=[], names=new Set();
    let offset=0, directorySize=0;
    for (const {name:input,blob} of entries) {
      const name=input.replace(/[\\/:*?"<>|]/g,'_').trim().slice(0,160) || '图片.png';
      const position=name.lastIndexOf('.');
      const base=position>0 ? name.slice(0,position) : name;
      const extension=position>0 ? name.slice(position) : '';
      let unique=name;
      for (let number=2;names.has(unique.toLowerCase());number++) unique=base+'-'+number+extension;
      names.add(unique.toLowerCase());
      const filename=encoder.encode(unique);
      const common=[[2,20],[2,0x800],[2,0],[2,0],[2,0x21],
        [4,await crc32(blob)],[4,blob.size],[4,blob.size],[2,filename.length],[2,0]];
      const local=header([[4,0x04034b50],...common]);
      const central=header([[4,0x02014b50],[2,20],...common,[2,0],[2,0],[2,0],[4,0],[4,offset]]);
      parts.push(local,filename,blob);
      directory.push(central,filename);
      offset+=local.byteLength+filename.length+blob.size;
      directorySize+=central.byteLength+filename.length;
    }
    const end=header([[4,0x06054b50],[2,0],[2,0],[2,entries.length],[2,entries.length],[4,directorySize],[4,offset],[2,0]]);
    return new Blob([...parts,...directory,end],{type:'application/zip'});
  }
  globalThis.MTArchive={zip};
})();

