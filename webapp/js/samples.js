// MTSamples — 内置展示样片：真实摄影作品，图片文件随站内嵌（assets/），不外链。
// 照片：Ludovic Delot / Pexels photo 15116820（橘猫），1400px 宽内嵌，署名见 assets/SAMPLE-CREDIT.txt。
(function (g) {
  'use strict';
  var SRC = 'assets/sample-cat.jpg';
  var cache = null, pending = null;
  function load() {
    if (cache) return Promise.resolve(cache);
    if (pending) return pending;
    pending = new Promise(function (resolve, reject) {
      var img = new Image();
      img.onload = function () {
        var c = document.createElement('canvas');
        c.width = img.naturalWidth; c.height = img.naturalHeight;
        c.getContext('2d').drawImage(img, 0, 0);
        cache = c; pending = null;
        resolve(c);
      };
      img.onerror = function () { pending = null; reject(new Error('样片图片加载失败')); };
      img.src = SRC;
    });
    return pending;
  }
  g.MTSamples = {
    list: [{ id: 'cat', name: '橘猫', credit: '照片：Ludovic Delot / Pexels' }],
    src: SRC,
    load: load,
    make: function () { return cache; }
  };
})(window);
