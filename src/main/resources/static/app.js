/*
 * P3-3：公共请求封装。原先 4 个页面各自内联一份 api()，行为略有差异
 * （有的假设响应一定是 JSON，遇到 405 空响应会二次抛错）。统一到此文件：
 * - 成功：返回解析后的 JSON（无响应体时返回 null）
 * - 失败：抛 Error，优先使用后端 {code,message} 的 message，否则用状态码文案
 * 挂在 window 上供页面内联脚本直接调用，保持调用方式不变。
 */
(function (global) {
  'use strict';

  async function api(path, options) {
    const res = await fetch(path, options);
    let data = null;
    try {
      data = await res.json();
    } catch (_) {
      // 非 JSON 响应（如 405 空响应）保留状态码文案
    }
    if (!res.ok) {
      const message = (data && data.message) || ('请求失败 ' + res.status);
      const error = new Error(message);
      error.status = res.status;
      error.body = data;
      throw error;
    }
    return data;
  }

  global.InternHelperApi = Object.freeze({ api: api });
  global.api = api;
})(window);
