importScripts('grabcut.js?v=selection2');
self.onmessage=({data:{img,rect,coverage}})=>{
  try {
    const result=coverage ? self.MTGrabCut.refine(img,coverage) : self.MTGrabCut.cut(img,rect);
    self.postMessage(result,[coverage ? result.buffer : result.data.buffer]);
  } catch(e){self.postMessage({error:e.message});}
};
