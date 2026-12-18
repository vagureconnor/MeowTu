importScripts('grabcut.js');
self.onmessage=({data:{img,rect}})=>{
  try {
    const result=self.MTGrabCut.cut(img,rect);
    self.postMessage(result,[result.data.buffer]);
  } catch(e){self.postMessage({error:e.message});}
};
