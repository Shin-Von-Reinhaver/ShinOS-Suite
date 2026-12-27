(function () {
  'use strict';

  let sequence = 0;
  const host = window.top || window;
  const pending = host.__shinOcrPending || (host.__shinOcrPending = Object.create(null));

  if (!host.__shinOcrResolve) {
    host.__shinOcrResolve = function (requestId, text, error) {
      const item = pending[requestId];
      if (!item) return;
      delete pending[requestId];
      clearTimeout(item.timeout);
      if (error) item.reject(new Error(error));
      else item.resolve({ text: String(text || '') });
    };
  }

  function toJpegDataUrl(source) {
    if (typeof source === 'string') {
      if (!source.startsWith('data:image/jpeg;base64,')) {
        throw new Error('Sumber OCR harus berupa gambar JPEG.');
      }
      return source;
    }
    if (!source || typeof source.toDataURL !== 'function') {
      throw new Error('Sumber gambar OCR tidak valid.');
    }
    const dataUrl = source.toDataURL('image/jpeg', 0.9);
    if (!dataUrl.startsWith('data:image/jpeg;base64,')) {
      throw new Error('Browser tidak dapat menyiapkan gambar OCR.');
    }
    return dataUrl;
  }

  window.ShinOcr = Object.freeze({
    recognize: function (source) {
      const bridge = window.ShinOcrBridge;
      const token = window.__shinOcrToken;
      if (!bridge || typeof bridge.recognize !== 'function' || !token) {
        return Promise.reject(new Error('Mesin OCR offline tidak tersedia di halaman ini.'));
      }

      let dataUrl;
      try {
        dataUrl = toJpegDataUrl(source);
      } catch (error) {
        return Promise.reject(error);
      }

      const requestId = 'ocr-' + Date.now().toString(36) + '-' + (++sequence).toString(36);
      return new Promise(function (resolve, reject) {
        const timeout = setTimeout(function () {
          delete pending[requestId];
          reject(new Error('OCR melewati batas waktu. Coba gambar yang lebih kecil.'));
        }, 90000);
        pending[requestId] = { resolve: resolve, reject: reject, timeout: timeout };
        try {
          bridge.recognize(token, requestId, dataUrl);
        } catch (error) {
          clearTimeout(timeout);
          delete pending[requestId];
          reject(error);
        }
      });
    }
  });
})();
