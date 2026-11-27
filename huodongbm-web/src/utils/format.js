export function fmtDate(value) {
  if (!value) return '-'
  return String(value).length >= 16 ? String(value).slice(0, 16) : String(value)
}

// 判断后端返回的时间字符串（"yyyy-MM-dd HH:mm:ss"，按东八区输出）是否已过去。
// 显式补 +08:00 后缀，避免浏览器在非东八区环境下把无时区串按本地时区解析而误判截止时间；
// 东八区浏览器下补与不补解析结果一致，行为不变。
export function isPast(value) {
  if (!value) return false
  const t = new Date(String(value).replace(' ', 'T') + '+08:00').getTime()
  return !isNaN(t) && t < Date.now()
}