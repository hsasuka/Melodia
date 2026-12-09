/**
 * @name Asuka音源
 * @description 仅 wy 渠道：官方短超时 → 高优先级(海棠NET/ikun/gdstudio 并发) → 低优先级(其余兜底)；失败冷却 + TTL 缓存 + 总超时；日志 __melodiaWyLog.dump()。
 * @version 1.1.0
 * @author hsasuka
 * @license MIT
 * @changelog
 *   - v1.1.0：调整分组——官方 2s；高优先级=海棠NET+ikun+gdstudio 5s（老牌后端给足时间）；低优先级=bileizhen+残像 4s；移除海棠CC（几乎全返回试听、无有效命中）。
 *   - v1.0.7：彻底移除脚本对全局 __melodiaLastBackend 的写入；backend 仅通过返回对象传递，避免全局变量优先导致来源标签串台（Asuka[wy]）。
 *   - v1.0.6：重构文件结构，后端表/并发分组/每组超时集中到顶部配置区，便于查看修改。
 *   - v1.0.5：改为返回 {url, backend} 对象而非只返回 URL 字符串，避免并发 resolve 共享 __melodiaLastBackend 导致来源标签丢失。
 *   - v1.0.4：脚本名改为 Asuka音源（短名 Asuka），后端"官方EAPI"改名"官方"；修复 changelog 里写 @xxx 导致插件名被污染的 bug。
 *   - v1.0.3：缩短前段超时（官方/海棠 3s），总预算 9s→11s，备选池可完整触发；bileizhen 与备选池合并并发。
 *   - v1.0.2：bileizhen 真机三首验证可播，恢复正式优先级，bileizhen 回到第三梯队。
 *   - v1.0.1：移除 HEAD 探测（沙盒把 HEAD 当 GET 触发 4MB 限制），改纯 URL 校验并过滤 musicrep-ts。
 */
(function () {
  'use strict'

  var lx = globalThis.lx
  if (!lx || !lx.request || !lx.on || !lx.send) throw new Error('缺少 LX 音源接口')

  // ============================================================================
  // ★★★ 配置区：改后端 / 改顺序 / 改超时，只看这一段 ★★★
  // ============================================================================

  // 全局参数
  var CFG = {
    totalTimeoutMs: 11000,    // 整次取链总预算（Melodia 宿主上限 12s，留 1s 余量）
    cooldownMs: 45000,        // 失败后端冷却时长
    cacheTtlMs: 60000,        // 成功缓存 TTL
    cacheRecheckMs: 15000,    // 缓存复检阈值：此时间内直接复用，之后每次复检
    maxCacheEntries: 200,
    logMax: 300
  }

  // 所有后端名称（想用哪个就写进下面的组里；名称对应下面的实现，一般不用管）
  //   官方 / 海棠NET / bileizhen / gdstudio / ikun / 残像
  var ALL_BACKENDS = ['官方', '海棠NET', 'bileizhen', 'gdstudio', 'ikun', '残像']

  // 执行分组：按顺序串行执行各组；组内并发，谁先出链谁赢。
  //   key = 组名（日志用）；timeout = 本组超时（ms）；backends = 本组后端名称数组
  //   合计 2s + 5s + 4s = 11s，与全局 totalTimeoutMs 对齐
  var GROUPS = [
    { key: '官方',     timeout: 2000, backends: ['官方'] },
    { key: '高优先级', timeout: 5000, backends: ['海棠NET', 'ikun', 'gdstudio'] },
    { key: '低优先级', timeout: 4000, backends: ['bileizhen', '残像'] }
  ]

  // 常量（一般不用改）
  var SOURCE = 'wy'
  var MUSIC_QUALITY = ['128k', '320k', 'flac']
  var WY_LEVEL = { '128k': 'standard', '320k': 'exhigh', flac: 'lossless' }
  var WY_BR = { '128k': 128, '320k': 320, flac: 740 }
  var UA_PC = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/122.0.0.0 Safari/537.36'
  var UA_API = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64)'
  var UA_HEAD = 'Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36'
  var EAPI_KEY = 'e82ckenh8dichen8'
  var EAPI_SIGN_PATH = '/api/song/enhance/player/url/v1'
  var EAPI_REQUEST_URL = 'https://interface3.music.163.com/eapi/song/enhance/player/url/v1'

  // ============================================================================
  // 以下为实现逻辑，一般不用改
  // ============================================================================

  // ---------- 日志 ----------
  var logBuffer = []
  function pushLog(level, msg) {
    try {
      var d = new Date()
      var ts = [d.getHours(), d.getMinutes(), d.getSeconds()].map(function (n) { return n < 10 ? '0' + n : '' + n }).join(':')
      logBuffer.push(ts + ' [' + level + '][wy] ' + msg)
      if (logBuffer.length > CFG.logMax) logBuffer.shift()
      if (typeof console !== 'undefined' && console.log) console.log(logBuffer[logBuffer.length - 1])
    } catch (e) {}
  }
  var LOG = {
    info: function (m) { pushLog('INFO', m) },
    warn: function (m) { pushLog('WARN', m) },
    error: function (m) { pushLog('ERROR', m) },
    dump: function () { return logBuffer.join('\n') },
    last: function (n) { return logBuffer.slice(-(Number(n) || 20)).join('\n') }
  }
  globalThis.__melodiaWyLog = { dump: LOG.dump, last: LOG.last }
  LOG.info('Asuka音源 v1.1.0 已加载')

  // ---------- 工具 ----------
  function trimUrl(u) {
    return typeof u === 'string' ? u.trim().replace(/\\u0026/g, '&') : ''
  }
  function getsongid(info) {
    info = info || {}
    return String(info.id || info.songmid || info.songId || info.hash || '').trim()
  }
  function pickUrl(obj) {
    if (!obj) return ''
    if (typeof obj === 'string') return /^https?:\/\//i.test(obj.trim()) ? obj.trim() : ''
    if (typeof obj !== 'object') return ''
    var keys = ['url', 'musicUrl', 'playUrl', 'play_url', 'src', 'link']
    for (var i = 0; i < keys.length; i++) {
      var v = obj[keys[i]]
      if (typeof v === 'string' && /^https?:\/\//i.test(v.trim())) return v.trim()
    }
    var containers = ['data', 'result', 'info']
    for (var j = 0; j < containers.length; j++) {
      var nested = pickUrl(obj[containers[j]])
      if (nested) return nested
    }
    return ''
  }
  function jsonBody(body) {
    try { return typeof body === 'string' ? JSON.parse(body) : body } catch (e) { return body }
  }
  function shortUrl(u) {
    var m = /^https?:\/\/([^/?#]+)/i.exec(String(u || ''))
    return m ? m[1] : String(u || '').slice(0, 60)
  }

  // ---------- HTTP ----------
  function request(url, opts) {
    opts = opts || {}
    var timeout = Number(opts.timeout || 3000)
    return new Promise(function (resolve, reject) {
      var settled = false
      var timer = setTimeout(function () {
        if (settled) return
        settled = true
        reject(new Error('请求超时 ' + timeout + 'ms: ' + shortUrl(url)))
      }, timeout + 500)
      lx.request(url, {
        method: opts.method || 'GET',
        headers: opts.headers || { 'User-Agent': UA_API },
        body: opts.body == null ? '' : (typeof opts.body === 'string' ? opts.body : JSON.stringify(opts.body)),
        timeout: timeout
      }, function (err, resp) {
        if (settled) return
        settled = true
        clearTimeout(timer)
        if (err) return reject(err instanceof Error ? err : new Error(String(err)))
        resolve(resp || {})
      })
    })
  }
  function fetchJson(url, opts) {
    return request(url, opts).then(function (resp) {
      var body = jsonBody(resp.body)
      if (resp.statusCode && resp.statusCode >= 400) throw new Error('HTTP ' + resp.statusCode)
      if (body && (body.code === 401 || body.code === 403 || body.code === 429 || body.status === 429)) {
        throw new Error('接口限流或鉴权失败 code=' + (body.code || body.status))
      }
      return body
    })
  }
  // URL 格式校验：沙盒把 HEAD 当 GET（会下载整首歌触发 4MB 限制），只做字符串判断
  function verifyAudio(url, ctx) {
    if (ctx && ctx.stopped) return Promise.reject(new Error('取链已结束'))
    var u = trimUrl(url)
    if (!/^https?:\/\//i.test(u)) return Promise.reject(new Error('不是 http(s) 直链'))
    if (/musicrep-ts/i.test(u)) return Promise.reject(new Error('试听/口播提示音链接'))
    return Promise.resolve(u)
  }

  // ---------- 官方 EAPI 加密 ----------
  function eapiParams(songId, quality) {
    var level = WY_LEVEL[quality] || 'standard'
    var text = JSON.stringify({ ids: [Number(songId)], level: level, encodeType: 'flac', immerseType: 'c51' })
    var digest = lx.utils.crypto.md5('nobody' + EAPI_SIGN_PATH + 'use' + text + 'md5forencrypt')
    var data = EAPI_SIGN_PATH + '-36cd479b6b5-' + text + '-36cd479b6b5-' + digest
    var encrypted = lx.utils.crypto.aesEncrypt(data, 'aes-128-ecb', EAPI_KEY, '')
    return String(encrypted || '').toUpperCase()
  }

  // ---------- 后端取链函数（对应顶部 BACKENDS 的 fetch） ----------
  function fetchOfficial(songId, quality, timeout) {
    var params = eapiParams(songId, quality)
    return fetchJson(EAPI_REQUEST_URL, {
      method: 'POST', timeout: timeout,
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded', 'User-Agent': UA_PC,
        'Referer': 'https://music.163.com/', 'Cookie': 'os=pc; appver=; osver=; deviceId=pyncm!'
      },
      body: 'params=' + params
    }).then(function (d) {
      var first = d && d.data && d.data[0]
      if (!first) throw new Error('EAPI 无数据')
      if (first.freeTrialInfo) throw new Error('VIP 试听片段，跳过')
      var url = trimUrl(first.url)
      if (!url || !/^https?:\/\//i.test(url)) throw new Error('EAPI 无直链')
      return url
    })
  }

  function fetchHaitangNet(songId, quality, timeout) {
    var level = WY_LEVEL[quality] || 'standard'
    return fetchJson('https://musicapi.haitangw.net/music/wy_song_kw.php?type=json&level=' + level + '&id=' + encodeURIComponent(songId), {
      timeout: timeout, headers: { 'User-Agent': UA_API, Accept: 'application/json' }
    }).then(function (d) { return pickUrl(d) || (d && d.url) || '' })
  }
  function fetchBileizhen(songId, quality) {
    var level = WY_LEVEL[quality] || 'standard'
    return Promise.resolve('https://api.bileizhen.top/api/netease?id=' + encodeURIComponent(songId) + '&level=' + level)
  }
  function fetchGdstudio(songId, quality, timeout) {
    var br = WY_BR[quality] || 128
    return fetchJson('https://music-api.gdstudio.xyz/api.php?types=url&source=netease&id=' + encodeURIComponent(songId) + '&br=' + br, {
      timeout: timeout, headers: { 'User-Agent': UA_API, Accept: 'application/json' }
    }).then(function (d) { return pickUrl(d) || (d && d.url) || '' })
  }
  function fetchIkun(songId, quality, timeout) {
    return fetchJson('https://c.wwwweb.top/music/url', {
      method: 'POST', timeout: timeout,
      headers: { 'Content-Type': 'application/json', 'User-Agent': 'lx-music-request/2.9.0' },
      body: { source: 'wy', musicId: String(songId), quality: quality }
    }).then(function (d) {
      if (d && d.code && d.code !== 200) throw new Error('ikun code=' + d.code + ' ' + (d.message || ''))
      return pickUrl(d)
    })
  }
  function fetchCanxiang(songId, quality, timeout) {
    return fetchJson('https://api.canxiang.cn/api/wyymusic?token=canxiang_token_2026&type=' + encodeURIComponent(quality) + '&id=' + encodeURIComponent(songId), {
      timeout: timeout, headers: { 'User-Agent': UA_API, Accept: 'application/json' }
    }).then(function (d) { return pickUrl(d) })
  }

  // ---------- 后端名称 → 实现映射（配置区用名称，这里做解析，一般不用改） ----------
  var BACKEND_MAP = {
    '官方':      { name: '官方',      fetch: fetchOfficial,   verify: false },

    '海棠NET':   { name: '海棠NET',   fetch: fetchHaitangNet, verify: true },
    'bileizhen': { name: 'bileizhen', fetch: fetchBileizhen,  verify: true },
    'gdstudio':  { name: 'gdstudio',  fetch: fetchGdstudio,   verify: true },
    'ikun':      { name: 'ikun',      fetch: fetchIkun,       verify: true },
    '残像':      { name: '残像',      fetch: fetchCanxiang,   verify: true }
  }
  function resolveGroup(group) {
    var list = []
    for (var i = 0; i < group.backends.length; i++) {
      var b = BACKEND_MAP[group.backends[i]]
      if (b) list.push(b)
    }
    return { key: group.key, timeout: group.timeout, backends: list }
  }
  // ---------- 冷却 / 缓存 ----------
  var cooldown = new Map()
  function isCooling(name) {
    var until = cooldown.get(name) || 0
    if (Date.now() < until) return true
    cooldown.delete(name)
    return false
  }
  function markFail(name) { cooldown.set(name, Date.now() + CFG.cooldownMs) }
  function markOk(name) { cooldown.delete(name) }

  var cache = new Map()
  function cacheKey(songId, quality) { return SOURCE + '|' + songId + '|' + quality }
  function cacheGet(key) { return cache.get(key) || null }
  function cachePut(key, item) {
    cache.delete(key)
    cache.set(key, item)
    while (cache.size > CFG.maxCacheEntries) cache.delete(cache.keys().next().value)
  }

  // ---------- 调度 ----------
  function timedOut(ctx) { return ctx.stopped || Date.now() >= ctx.deadline }

  function runOne(backend, songId, quality, ctx, groupTimeout) {
    if (timedOut(ctx)) return Promise.reject(new Error('已超时'))
    var t0 = Date.now()
    var name = backend.name

    LOG.info('尝试 ' + name + ' songId=' + songId + ' q=' + quality)
    return Promise.resolve().then(function () {
      return backend.fetch(songId, quality, groupTimeout)
    }).then(function (url) {
      url = trimUrl(url)
      if (!url || !/^https?:\/\//i.test(url)) throw new Error('无有效 URL')
      var ms = Date.now() - t0
      if (backend.verify) {
        return verifyAudio(url, ctx).then(function () { return { url: url, ms: ms } })
      }
      return { url: url, ms: ms }
    })
  }

  // 组内并发，第一个通过校验的胜出
  function raceGroup(group, groupTimeout, songId, quality, ctx, groupKey) {
    if (!group.length || timedOut(ctx)) return Promise.resolve(null)
    return new Promise(function (resolve) {
      var settled = false
      var remaining = group.length
      var errors = []
      function done(result) {
        if (settled) return
        settled = true
        clearTimeout(groupTimer)
        resolve(result || null)
      }
      // 组级超时：到点本组结束（各后端请求用同一 groupTimeout，这里兜底防卡住）
      var groupTimer = setTimeout(function () {
        if (settled) return
        LOG.warn(groupKey + ' 超时 ' + groupTimeout + 'ms，进入下一组')
        done(null)
      }, groupTimeout)
      if (groupTimer && typeof groupTimer.unref === 'function') groupTimer.unref()
      group.forEach(function (backend) {
        runOne(backend, songId, quality, ctx, groupTimeout).then(function (hit) {
          if (settled) return
          markOk(backend.name)
          LOG.info('成功 ' + backend.name + ' ' + hit.ms + 'ms -> ' + hit.url)
          // backend 只通过返回对象传递，不写全局 __melodiaLastBackend（并发 resolve 会互相污染）
          done({ url: hit.url, backend: backend.name })
        }, function (err) {
          if (settled || ctx.stopped) return
          markFail(backend.name)
          var msg = err && err.message ? err.message : String(err)
          LOG.warn(backend.name + ' 失败: ' + msg)
          errors.push(backend.name + ': ' + msg)
          if (--remaining === 0) {
            LOG.warn('本组全部失败: ' + errors.join(' | '))
            done(null)
          }
        })
      })
    })
  }

  function makeContext() {
    var ctx = { deadline: Date.now() + CFG.totalTimeoutMs, stopped: false, timer: null }
    ctx.timer = setTimeout(function () {
      ctx.stopped = true
      LOG.warn('总超时 ' + CFG.totalTimeoutMs + 'ms，停止等待')
    }, CFG.totalTimeoutMs)
    if (ctx.timer && typeof ctx.timer.unref === 'function') ctx.timer.unref()
    return ctx
  }

  function resolveMusic(songId, quality, ctx) {
    if (!songId) return Promise.reject(new Error('缺少歌曲 ID'))
    quality = MUSIC_QUALITY.indexOf(quality) >= 0 ? quality : '128k'
    var key = cacheKey(songId, quality)
    var cached = cacheGet(key)
    if (cached && Date.now() - cached.at < CFG.cacheRecheckMs) {
      LOG.info('缓存命中 ' + songId + ' ' + quality + ' -> ' + cached.backend)
      // backend 只通过返回对象传递，不写全局变量
      return Promise.resolve({ url: cached.url, backend: cached.backend })
    }

    function attempt() {
      var idx = 0
      function next() {
        if (idx >= GROUPS.length || timedOut(ctx)) {
          ctx.stopped = true
          clearTimeout(ctx.timer)
          return Promise.resolve(null)
        }
        var group = resolveGroup(GROUPS[idx++])
        var hot = group.backends.filter(function (b) { return !isCooling(b.name) })
        if (!hot.length) return next()
        return raceGroup(hot, group.timeout, songId, quality, ctx, group.key).then(function (hit) {
          if (hit) return hit
          return next()
        })
      }
      return next()
    }

    var work = cached ? verifyAudio(cached.url, ctx).then(function () {
      LOG.info('缓存复检通过 ' + songId)
      // backend 只通过返回对象传递，不写全局变量
      return { url: cached.url, backend: cached.backend }
    }).catch(function () {
      LOG.info('缓存失效，重新取链 ' + songId)
      return attempt()
    }) : attempt()

    return work.then(function (hit) {
      clearTimeout(ctx.timer)
      if (!hit) throw new Error('所有 wy 后端均失败')
      cachePut(key, { url: hit.url, backend: hit.backend, at: Date.now() })
      LOG.info('取链完成 ' + songId + ' 后端=' + hit.backend + ' -> ' + shortUrl(hit.url))
      return { url: hit.url, backend: hit.backend }
    }, function (err) {
      clearTimeout(ctx.timer)
      throw err
    })
  }

  // ---------- LX 事件注册 ----------
  var pending = new Map()
  lx.on(lx.EVENT_NAMES.request, function (req) {
    if (!req || req.action !== 'musicUrl') return Promise.reject(new Error('仅支持 musicUrl'))
    if (req.source && req.source !== 'wy') return Promise.reject(new Error('本音源仅支持 wy，收到=' + req.source))
    var info = req.info || {}
    var songId = getsongid(info.musicInfo)
    var quality = String(info.type || '128k')
    var key = songId + '|' + quality
    if (pending.has(key)) return pending.get(key)
    var ctx = makeContext()
    var task = resolveMusic(songId, quality, ctx).then(function (result) {
      pending.delete(key)
      return result
    }, function (err) {
      pending.delete(key)
      throw err
    })
    pending.set(key, task)
    return task
  })

  lx.send(lx.EVENT_NAMES.inited, {
    status: true,
    openDevTools: false,
    sources: {
      wy: { name: 'Asuka音源', type: 'music', actions: ['musicUrl'], qualitys: MUSIC_QUALITY }
    }
  })
})();
