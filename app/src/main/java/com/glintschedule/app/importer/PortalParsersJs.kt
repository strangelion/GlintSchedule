package com.glintschedule.app.importer

enum class PortalAdapterType(val label: String, val key: String, val hint: String) {
    AUTO("自动智能识别（推荐）", "auto", "自动适配常见教务系统表格"),
    NEW_ZF("新正方教务 (ZFSoft)", "new_zf", "支持绝大多数新版正方教务"),
    OLD_ZF("旧正方教务", "old_zf", "经典 #Table1 页面"),
    QIANGZHI("强智教务 (QZ)", "qiangzhi", "支持 #kbtable / .kbcontent"),
    SHUWEI("树维 / 金智教务", "shuwei", "支持 #manualArrangeCourseTable"),
    URP("URP 教务", "urp", "支持常见 URP 课表页面"),
    KINGOSOFT("青果教务 (Kingosoft)", "kingosoft", "自动穿透嵌套 iframe 表格"),
    AISCHEDULE("小爱 AISchedule 脚本", "aischedule", "兼容 scheduleHtmlProvider / Parser / Timer"),
    CUSTOM("自定义 JS 脚本", "custom", "返回 {courses, unscheduled} 或课程数组");

    companion object {
        fun fromSystemType(type: String): PortalAdapterType =
            entries.firstOrNull { it.key.equals(type.trim(), ignoreCase = true) } ?: AUTO
    }
}

object PortalParsersJs {

    fun scriptFor(adapter: PortalAdapterType, customScript: String = ""): String {
        if (adapter == PortalAdapterType.CUSTOM && customScript.isNotBlank()) {
            return "(function(){ try { var r = (function(){ $customScript })(); return JSON.stringify(r || []); } catch(e) { return JSON.stringify({courses:[],unscheduled:[],error:String(e)}); } })();"
        }
        return UNIVERSAL_EXTRACTOR_JS.replace("__MODE__", adapter.key)
    }

    /**
     * Builds a self-contained XiaoAi AISchedule runtime that executes open-source
     * `scheduleHtmlProvider` + `scheduleHtmlParser` (+ optional `scheduleTimer`) inside the
     * isolated :importer WebView and sends results back via `window.GlintScheduleBridge` (with legacy fallback).
     */
    fun buildAiScheduleRunnerJs(
        providerJs: String,
        parserJs: String,
        timerJs: String? = null
    ): String {
        val safeTimer = timerJs.orEmpty()
        return """
(async function() {
  try {
    // Lightweight DOMParser-backed cheerio shim for open-source AISchedule parsers
    function makeCheerio(docRoot) {
      function wrap(nodes) {
        var arr = Array.prototype.slice.call(nodes || []);
        var api = Object.create(null);
        api.length = arr.length;
        for (var i = 0; i < arr.length; i++) api[i] = arr[i];
        api.each = function(cb) {
          arr.forEach(function(el, idx) { cb.call(el, idx, el); });
          return api;
        };
        api.map = function(cb) {
          return arr.map(function(el, idx) { return cb.call(el, idx, el); });
        };
        api.find = function(sel) {
          var found = [];
          arr.forEach(function(el) {
            if (el && el.querySelectorAll) {
              Array.prototype.push.apply(found, el.querySelectorAll(sel));
            }
          });
          return wrap(found);
        };
        api.eq = function(i) { return wrap(arr[i] ? [arr[i]] : []); };
        api.first = function() { return wrap(arr[0] ? [arr[0]] : []); };
        api.children = function(sel) {
          var kids = [];
          arr.forEach(function(el) {
            if (!el || !el.children) return;
            for (var k = 0; k < el.children.length; k++) {
              if (!sel || (el.children[k].matches && el.children[k].matches(sel))) kids.push(el.children[k]);
            }
          });
          return wrap(kids);
        };
        api.parent = function() {
          return wrap(arr.map(function(el) { return el && el.parentElement; }).filter(Boolean));
        };
        api.text = function() {
          return arr.map(function(el) { return el ? (el.textContent || '') : ''; }).join('');
        };
        api.html = function() {
          return arr[0] ? (arr[0].innerHTML || '') : '';
        };
        api.attr = function(name) {
          return arr[0] && arr[0].getAttribute ? arr[0].getAttribute(name) : undefined;
        };
        api.toArray = function() { return arr; };
        return api;
      }
      var fn = function(sel, ctx) {
        if (!sel) return wrap([]);
        if (typeof sel === 'string') {
          var s = sel.trim();
          if (s.charAt(0) === '<') {
            var tmp = docRoot.createElement('div');
            tmp.innerHTML = s;
            return wrap(tmp.childNodes);
          }
          var base = (ctx && ctx.querySelectorAll) ? ctx : docRoot;
          return wrap(base.querySelectorAll(s));
        }
        if (sel.nodeType) return wrap([sel]);
        if (Array.isArray(sel)) return wrap(sel);
        return wrap([]);
      };
      fn.html = function() { return docRoot.documentElement ? docRoot.documentElement.innerHTML : ''; };
      return fn;
    }

    window.cheerio = {
      load: function(html) {
        var doc = new DOMParser().parseFromString('<div>' + (html || '') + '</div>', 'text/html');
        return makeCheerio(doc);
      }
    };
    window.${'$'} = window.cheerio.load(document.documentElement ? document.documentElement.innerHTML : '');
    window.loadTool = async function() { return true; };
    window.AIScheduleAlert = async function(msg) { console.log('AIScheduleAlert:', msg); return true; };
    window.AIScheduleConfirm = async function() { return true; };
    window.AISchedulePrompt = async function(opts) { return (opts && opts.defaultText) || ''; };
    window.AIScheduleSelect = async function(opts) { return (opts && opts.selectList && opts.selectList[0]) || ''; };

    // Load user / open-source AISchedule functions
    $providerJs
    $parserJs
    $safeTimer

    var html = '';
    if (typeof scheduleHtmlProvider === 'function') {
      html = await scheduleHtmlProvider();
    } else {
      html = document.documentElement ? document.documentElement.outerHTML : '';
    }
    var parsed = [];
    if (typeof scheduleHtmlParser === 'function') {
      parsed = await scheduleHtmlParser(html);
    }
    var sectionTimes = null;
    if (typeof scheduleTimer === 'function') {
      try {
        var timerRes = await scheduleTimer();
        if (timerRes && Array.isArray(timerRes.sections)) {
          sectionTimes = timerRes.sections;
        }
      } catch (te) {}
    }

    var payload = Array.isArray(parsed)
      ? { courses: parsed, unscheduled: [], sectionTimes: sectionTimes }
      : { courses: (parsed && parsed.courses) || [], unscheduled: (parsed && parsed.unscheduled) || [], sectionTimes: sectionTimes };
    var out = JSON.stringify(payload);
    var __gsBridge = window.GlintScheduleBridge || window.PureScheduleBridge; if (__gsBridge && __gsBridge.onResult) {
      __gsBridge.onResult(out);
    }
    return out;
  } catch (e) {
    var err = String(e && e.stack ? e.stack : e);
    var __gsBridgeErr = window.GlintScheduleBridge || window.PureScheduleBridge; if (__gsBridgeErr && __gsBridgeErr.onError) {
      __gsBridgeErr.onError(err);
    }
    return JSON.stringify({ courses: [], unscheduled: [], error: err });
  }
})();
        """.trimIndent()
    }

    private const val UNIVERSAL_EXTRACTOR_JS = """
(function() {
  var mode = '__MODE__';
  var results = [];
  var unscheduled = [];

  function collectDocs(win, acc) {
    try {
      if (win && win.document) acc.push(win.document);
      if (win && win.frames) {
        for (var i = 0; i < win.frames.length; i++) {
          collectDocs(win.frames[i], acc);
        }
      }
    } catch (e) {}
    return acc;
  }

  function clean(s) {
    return (s || '').replace(/\u00a0/g, ' ').replace(/\s+/g, ' ').trim();
  }

  function isGarbageCourseName(s) {
    var t = clean(s);
    if (!t || t.length < 2) return true;
    // Pure time-rail labels, period headings, weekday headers
    if (/^(?:第?\s*\d{1,2}\s*节(?:\s*[\(（].*[\)）])?|上午|下午|晚上|晚间|节次|时间|星期[一二三四五六日天]|周[一二三四五六日天])$/.test(t)) return true;
    // Pure week strings like "1-13周", "第14周", "1-12,14-17周(单)"
    if (/^(?:第\s*)?\d+(?:\s*[-,~，至–—]\s*\d+)*\s*周(?:\s*[\(（]?[单双]周?[\)）]?)?$/.test(t)) return true;
    // Pure section ranges like "1-2节"
    if (/^(?:第\s*)?\d{1,2}\s*[-~至–—]\s*\d{1,2}\s*节$/.test(t)) return true;
    // Pure starred teacher names like "王瑞宁*"
    if (/^[^\s]{1,8}\*+$/.test(t)) return true;
    return false;
  }

  function parseSections(text) {
    var m = (text || '').match(/(\d+)\s*[-~至–—]\s*(\d+)\s*节?/);
    if (m) return [parseInt(m[1], 10), parseInt(m[2], 10)];
    var s = (text || '').match(/第?\s*(\d+)\s*节/);
    if (s) {
      var n = parseInt(s[1], 10);
      return [n, n];
    }
    return null;
  }

  function parseWeeks(text) {
    var m = (text || '').match(/(\d+\s*[-~至–—]?\s*\d*\s*(?:,\s*\d+\s*[-~至–—]?\s*\d*)*\s*周?\s*(?:\(?[单双]周?\)?)?)/);
    if (m && /\d/.test(m[1])) return clean(m[1]);
    return '1-16周';
  }

  function parseUnscheduledBlocks(doc) {
    var out = [];
    // ZFSoft / QZ / common "实践课程 / 未排课 / 其他课程" containers
    var boxes = doc.querySelectorAll('.other_course, .not_arrange, #qtCourse, [id*="practice"], [id*="sjk"]');
    boxes.forEach(function(box) {
      var txt = (box.innerText || '').trim();
      if (!txt) return;
      txt.split('\n').map(clean).filter(function(l) { return l.length >= 2; }).forEach(function(line) {
        if (/^(实践|未排|其他课程|序号)/.test(line)) return;
        out.push({ name: line.slice(0, 40), teacher: '', credits: 0, note: '教务未排时间课程' });
      });
    });
    return out;
  }

  function parseNewZf(doc) {
    var out = [];
    var items = doc.querySelectorAll('.timetable_con, #kbgrid_table_0 td .timetable_con, #ylkbTable .timetable_con, .kbappTimetableCourseRenderCourseItem');
    items.forEach(function(item) {
      var td = item.closest('td');
      var day = 1, startSec = 1, endSec = 2;
      if (td && td.id && td.id.indexOf('-') !== -1) {
        var p = td.id.split('-');
        day = parseInt(p[0], 10) || 1;
        startSec = parseInt(p[1], 10) || 1;
        endSec = startSec + Math.max(1, (td.rowSpan || 2)) - 1;
      }
      var titleEl = item.querySelector('.title, font');
      var name = clean(titleEl ? titleEl.textContent : (item.innerText || '').split('\n')[0]);
      if (!name) return;
      var raw = item.innerText || item.textContent || '';
      var sec = parseSections(raw);
      if (sec) { startSec = sec[0]; endSec = sec[1]; }
      var weeks = parseWeeks(raw);
      var loc = '', teacher = '';
      var ps = item.querySelectorAll('p, font');
      ps.forEach(function(el) {
        var t = clean(el.textContent);
        if (!t || t === name) return;
        if (/周/.test(t) && /\d/.test(t)) { weeks = parseWeeks(t); }
        else if (/楼|室|馆|教|操场|实验|\d{3}/.test(t) && !loc) { loc = t.replace(/^[上课地点：:\s]+/, ''); }
        else if (!teacher && t.length <= 12 && !/\d/.test(t)) { teacher = t.replace(/^[教师：:\s]+/, ''); }
      });
      out.push({ name: name, teacher: teacher, location: loc, dayOfWeek: day, startSection: startSec, endSection: endSec, weeks: weeks });
    });
    return out;
  }

  function parseQiangZhi(doc) {
    var out = [];
    var cells = doc.querySelectorAll('#kbtable td .kbcontent, .kbcontent');
    cells.forEach(function(cell) {
      var html = cell.innerHTML || '';
      if (!clean(cell.textContent)) return;
      var td = cell.closest('td');
      var colIdx = td ? td.cellIndex : 1;
      var tr = td ? td.closest('tr') : null;
      var rowIdx = tr ? tr.rowIndex : 1;
      var day = Math.min(7, Math.max(1, colIdx));
      var startSec = Math.max(1, (rowIdx - 1) * 2 + 1);
      var blocks = html.split(/-{5,}/);
      blocks.forEach(function(blk) {
        var tmp = doc.createElement('div');
        tmp.innerHTML = blk;
        var lines = (tmp.innerText || '').split('\n').map(clean).filter(Boolean);
        if (lines.length === 0) return;
        var name = lines[0];
        var teacherEl = tmp.querySelector("font[title*='老师'], font[title*='教师']");
        var weekEl = tmp.querySelector("font[title*='周']");
        var roomEl = tmp.querySelector("font[title*='教室']");
        var teacher = teacherEl ? clean(teacherEl.textContent) : (lines[1] || '');
        var weeks = weekEl ? clean(weekEl.textContent) : parseWeeks(tmp.innerText || '');
        var room = roomEl ? clean(roomEl.textContent) : (lines[3] || '');
        var sec = parseSections(weeks);
        var s = sec ? sec[0] : startSec;
        var e = sec ? sec[1] : (startSec + 1);
        out.push({ name: name, teacher: teacher, location: room, dayOfWeek: day, startSection: s, endSection: e, weeks: weeks });
      });
    });
    return out;
  }

  function parseOldZf(doc) {
    var out = [];
    var table = doc.querySelector('#Table1, #Table6, table.blacktab');
    if (!table || !table.rows || table.rows.length < 3) return out;
    var dayMap = { '一': 1, '二': 2, '三': 3, '四': 4, '五': 5, '六': 6, '日': 7, '天': 7 };
    var headerCells = table.rows[0].cells;
    var dayCols = [];
    for (var c = 0; c < headerCells.length; c++) {
      var ht = clean(headerCells[c].textContent);
      var hm = ht.match(/(?:星期|周)\s*([一二三四五六日天])/);
      if (hm && dayMap[hm[1]]) {
        var hr = headerCells[c].getBoundingClientRect();
        dayCols.push({ day: dayMap[hm[1]], left: hr.left, right: hr.right });
      }
    }
    if (dayCols.length < 5) return out;
    for (var r = 1; r < table.rows.length; r++) {
      var cells = table.rows[r].cells;
      for (var ci = 0; ci < cells.length; ci++) {
        var td = cells[ci];
        var html = td.innerHTML || '';
        if (!clean(td.textContent) || clean(td.textContent).length < 4) continue;
        var cr = td.getBoundingClientRect();
        var cx = (cr.left + cr.right) / 2;
        var day = null;
        var bestDist = 1e9;
        for (var d = 0; d < dayCols.length; d++) {
          var col = dayCols[d];
          if (col.right <= col.left) continue;
          if (cx >= col.left - 6 && cx <= col.right + 6) { day = col.day; break; }
          var dist = Math.abs(cx - (col.left + col.right) / 2);
          if (dist < bestDist) { bestDist = dist; day = col.day; }
        }
        if (!day) continue;
        var parts = html.split(/<br\s*\/?>\s*<br\s*\/?>/i);
        parts.forEach(function(blk) {
          var lines = blk.split(/<br\s*\/?>/i).map(function(l) {
            var tmp = doc.createElement('div');
            tmp.innerHTML = l;
            return clean(tmp.textContent);
          }).filter(Boolean);
          if (lines.length < 2) return;
          var name = lines[0];
          if (isGarbageCourseName(name)) return;
          var joined = lines.join(' ');
          var dm = joined.match(/周([一二三四五六日天])第([\d,]+)节/);
          var parsedDay = dm && dayMap[dm[1]] ? dayMap[dm[1]] : day;
          var startSec = r, endSec = r + Math.max(0, (td.rowSpan || 1) - 1);
          if (dm && dm[2]) {
            var nums = dm[2].split(',').map(function(x) { return parseInt(x, 10); }).filter(Boolean);
            if (nums.length > 0) { startSec = Math.min.apply(null, nums); endSec = Math.max.apply(null, nums); }
          } else {
            var sec = parseSections(joined);
            if (sec) { startSec = sec[0]; endSec = sec[1]; }
          }
          var wm = joined.match(/\{第?([^}]+)\}/);
          var weeks = wm ? clean(wm[1]) : parseWeeks(joined);
          var teacher = lines[2] || '';
          var loc = lines[3] || '';
          if (teacher && /楼|室|馆|教|\d{3}/.test(teacher) && !loc) { loc = teacher; teacher = ''; }
          out.push({ name: name, teacher: teacher, location: loc, dayOfWeek: parsedDay, startSection: startSec, endSection: endSec, weeks: weeks });
        });
      }
    }
    return out;
  }

  function parseShuwei(doc) {
    var out = [];
    // Strategy 1: canonical Supwisdom/EAMS inline TaskActivity scripts
    var scripts = doc.querySelectorAll('script');
    var actRe = /new\s+TaskActivity\(([^)]*)\)/g;
    var unitRe = /var\s+unitCount\s*=\s*(\d+)/;
    for (var s = 0; s < scripts.length; s++) {
      var code = scripts[s].textContent || '';
      if (code.indexOf('TaskActivity') === -1) continue;
      var um = code.match(unitRe);
      var unitCount = um ? parseInt(um[1], 10) : 12;
      var chunks = code.split(/activity\s*=\s*new\s+TaskActivity\(/);
      for (var i = 1; i < chunks.length; i++) {
        var chunk = chunks[i];
        var argsEnd = chunk.indexOf(');');
        if (argsEnd === -1) continue;
        var argsRaw = chunk.slice(0, argsEnd);
        var args = [];
        var argRe = /"([^"]*)"|'([^']*)'/g;
        var am;
        while ((am = argRe.exec(argsRaw)) !== null) {
          args.push(am[1] !== undefined ? am[1] : (am[2] || ''));
        }
        if (args.length < 7) continue;
        var teacher = clean(args[1]);
        var name = clean(args[3]).replace(/\([^)]*\)$/, '');
        var room = clean(args[5]);
        var validWeeks = args[6] || '';
        if (isGarbageCourseName(name)) continue;
        var weekList = [];
        for (var wi = 1; wi < validWeeks.length && wi <= 30; wi++) {
          if (validWeeks.charAt(wi) === '1') weekList.push(wi);
        }
        var dayUnitPairs = [];
        var idxRe = /index\s*=\s*(\d+)\s*\*\s*unitCount\s*\+\s*(\d+)/g;
        var im;
        while ((im = idxRe.exec(chunk)) !== null) {
          dayUnitPairs.push([parseInt(im[1], 10) + 1, parseInt(im[2], 10) + 1]);
        }
        var byDay = {};
        dayUnitPairs.forEach(function(p) {
          if (p[0] >= 1 && p[0] <= 7) {
            if (!byDay[p[0]]) byDay[p[0]] = [];
            byDay[p[0]].push(p[1]);
          }
        });
        Object.keys(byDay).forEach(function(dk) {
          var units = byDay[dk].sort(function(a, b) { return a - b; });
          var startSec = units[0];
          var endSec = units[units.length - 1];
          out.push({
            name: name,
            teacher: teacher,
            location: room,
            dayOfWeek: parseInt(dk, 10),
            startSection: startSec,
            endSection: Math.min(unitCount, Math.max(startSec, endSec)),
            weekList: weekList.length > 0 ? weekList : undefined,
            weeks: weekList.length === 0 ? '1-16周' : undefined
          });
        });
      }
    }
    if (out.length > 0) return out;
    // Strategy 2: fallback to #manualArrangeCourseTable grid
    var manual = doc.querySelector('#manualArrangeCourseTable');
    if (manual) {
      var temp = parseTableHeuristic(doc);
      if (temp.length > 0) return temp;
    }
    return out;
  }

  function parseTableHeuristic(doc) {
    var out = [];
    var tables = doc.querySelectorAll('table');
    var dayMap = { '一': 1, '二': 2, '三': 3, '四': 4, '五': 5, '六': 6, '日': 7, '天': 7 };
    tables.forEach(function(table) {
      var rows = table.rows;
      if (!rows || rows.length < 3) return;
      var headerRow = rows[0];
      var dayCols = [];
      for (var c = 0; c < headerRow.cells.length; c++) {
        var hCell = headerRow.cells[c];
        var hText = clean(hCell.textContent);
        var m = hText.match(/(?:星期|周)\s*([一二三四五六日天])/);
        if (m && dayMap[m[1]]) {
          var hr = hCell.getBoundingClientRect();
          dayCols.push({ day: dayMap[m[1]], left: hr.left, right: hr.right, colIdx: c });
        }
      }
      if (dayCols.length < 5) return;

      for (var r = 1; r < rows.length; r++) {
        var cells = rows[r].cells;
        for (var c = 0; c < cells.length; c++) {
          var cell = cells[c];
          var txt = (cell.innerText || '').trim();
          if (txt.length < 2 || txt === '&nbsp;') continue;
          // Match weekday column using header bounding rect so rowSpan cells (上午/下午) never shift columns
          var cr = cell.getBoundingClientRect();
          var centerX = (cr.left + cr.right) / 2;
          var day = null;
          if (cr.width > 0) {
            var bestDist = 1e9;
            for (var d = 0; d < dayCols.length; d++) {
              var col = dayCols[d];
              if (col.right <= col.left) continue;
              if (centerX >= col.left - 6 && centerX <= col.right + 6) {
                day = col.day;
                break;
              }
              var dist = Math.abs(centerX - (col.left + col.right) / 2);
              if (dist < bestDist) { bestDist = dist; day = col.day; }
            }
          }
          if (!day) continue;
          var blocks = txt.split(/\n{2,}/);
          blocks.forEach(function(blk) {
            var lines = blk.split('\n').map(clean).filter(Boolean);
            if (lines.length === 0) return;
            var name = lines[0].replace(/^\*/, '');
            if (isGarbageCourseName(name)) return;
            var joined = lines.join(' ');
            var sec = parseSections(joined);
            var startSec = sec ? sec[0] : r;
            var endSec = sec ? sec[1] : (r + Math.max(0, (cell.rowSpan || 1) - 1));
            var weeks = parseWeeks(joined);
            var loc = '', teacher = '';
            for (var i = 1; i < lines.length; i++) {
              var l = lines[i];
              if (/周/.test(l) && /\d/.test(l)) continue;
              if (/楼|室|馆|教|实验|\d{3}/.test(l) && !loc) loc = l;
              else if (!teacher && l.length <= 12) teacher = l;
            }
            out.push({ name: name, teacher: teacher, location: loc, dayOfWeek: day, startSection: startSec, endSection: endSec, weeks: weeks });
          });
        }
      }
    });
    return out;
  }

  function parseModernFrameworkGrid(doc) {
    var out = [];
    // Support modern Vue/React/ElementUI/AntDesign timetables (e.g. customized smart portals)
    var tables = doc.querySelectorAll('.el-table, .ant-table, [class*="schedule-table"], [class*="timetable"], [class*="course-table"]');
    var dayMap = { '一': 1, '二': 2, '三': 3, '四': 4, '五': 5, '六': 6, '日': 7, '天': 7 };
    tables.forEach(function(container) {
      var headers = container.querySelectorAll('th, [class*="header"] > div, [class*="week"] > div');
      var colToDay = {};
      var matched = 0;
      headers.forEach(function(h, idx) {
        var t = clean(h.textContent);
        var m = t.match(/(?:星期|周)\s*([一二三四五六日天])/);
        if (m && dayMap[m[1]]) {
          colToDay[idx] = dayMap[m[1]];
          matched++;
        }
      });
      if (matched < 5) return;
      var rows = container.querySelectorAll('tbody tr, .el-table__row, .ant-table-row');
      rows.forEach(function(row, rIdx) {
        var cells = row.querySelectorAll('td');
        cells.forEach(function(cell, cIdx) {
          var day = colToDay[cIdx];
          if (!day) return;
          var txt = (cell.innerText || cell.textContent || '').trim();
          if (txt.length < 2) return;
          var lines = txt.split('\n').map(clean).filter(Boolean);
          if (lines.length === 0) return;
          var joined = lines.join(' ');
          var sec = parseSections(joined);
          var startSec = sec ? sec[0] : (rIdx + 1);
          var endSec = sec ? sec[1] : (rIdx + 1);
          var weeks = parseWeeks(joined);
          var loc = '', teacher = '';
          for (var i = 1; i < lines.length; i++) {
            var l = lines[i];
            if (/周/.test(l) && /\d/.test(l)) continue;
            if (/楼|室|馆|教|实验|\d{3}/.test(l) && !loc) loc = l;
            else if (!teacher && l.length <= 12) teacher = l;
          }
          out.push({ name: lines[0], teacher: teacher, location: loc, dayOfWeek: day, startSection: startSec, endSection: endSec, weeks: weeks });
        });
      });
    });
    return out;
  }

  function extractSectionTimes(doc) {
    var map = {};
    var els = doc.querySelectorAll('td, th, div, span, li');
    var re = /第\s*(\d{1,2})\s*节[\s\n]*[\(（]?\s*(\d{1,2}:\d{2})\s*[-~至–—]\s*(\d{1,2}:\d{2})\s*[\)）]?/g;
    for (var i = 0; i < els.length; i++) {
      var el = els[i];
      if (el.children && el.children.length > 3) continue;
      var txt = (el.innerText || el.textContent || '').trim();
      if (!txt || txt.length > 80) continue;
      var m;
      re.lastIndex = 0;
      while ((m = re.exec(txt)) !== null) {
        var sec = parseInt(m[1], 10);
        if (sec >= 1 && sec <= 20 && !map[sec]) {
          map[sec] = { sectionNumber: sec, startTime: m[2].length === 4 ? '0' + m[2] : m[2], endTime: m[3].length === 4 ? '0' + m[3] : m[3] };
        }
      }
    }
    var list = Object.keys(map).map(function(k) { return map[k]; });
    list.sort(function(a, b) { return a.sectionNumber - b.sectionNumber; });
    return list;
  }

  function extractSemesterMeta(doc) {
    var currentWeek = null;
    var semesterName = null;
    var text = (doc.body ? (doc.body.innerText || '') : '').slice(0, 6000);
    var full = text.match(/(20\d{2}\s*[-~]\s*20\d{2}\s*[春夏秋冬季学期]{0,4})\s*第\s*(\d{1,2})\s*周/);
    if (full) {
      semesterName = clean(full[1]);
      var w = parseInt(full[2], 10);
      if (w >= 1 && w <= 30) currentWeek = w;
    } else {
      var wm = text.match(/第\s*(\d{1,2})\s*周\s*(?:星期|周)[一二三四五六日天]/);
      if (wm) {
        var w2 = parseInt(wm[1], 10);
        if (w2 >= 1 && w2 <= 30) currentWeek = w2;
      }
    }
    return { currentWeek: currentWeek, semesterName: semesterName };
  }

  function parseGeometricBlocks(doc) {
    var out = [];
    var dayMap = { '一': 1, '二': 2, '三': 3, '四': 4, '五': 5, '六': 6, '日': 7, '天': 7 };
    var headers = [];
    var headerCandidates = doc.querySelectorAll('th, td, div, span');
    for (var i = 0; i < headerCandidates.length; i++) {
      var h = headerCandidates[i];
      if (h.children && h.children.length > 2) continue;
      var ht = clean(h.innerText || h.textContent);
      if (ht.length > 10) continue;
      var hm = ht.match(/^(?:星期|周)\s*([一二三四五六日天])$/);
      if (!hm || !dayMap[hm[1]]) continue;
      var hr = h.getBoundingClientRect();
      if (hr.width < 18 || hr.height < 10) continue;
      headers.push({ day: dayMap[hm[1]], left: hr.left, right: hr.right, top: hr.top });
    }
    // Keep one best row of weekday headers (most days aligned at similar top)
    if (headers.length < 5) return [];
    var bestGroup = headers;
    for (var g = 0; g < headers.length; g++) {
      var grp = headers.filter(function(x) { return Math.abs(x.top - headers[g].top) < 16; });
      if (grp.length >= 5 && grp.length <= 7) {
        var uniq = {};
        grp.forEach(function(x) { uniq[x.day] = x; });
        var arr = Object.keys(uniq).map(function(k) { return uniq[k]; });
        if (arr.length >= 5) { bestGroup = arr; break; }
      }
    }
    if (bestGroup.length < 5) return [];

    var weekRe = /(?:第\s*\d+(?:\s*[-,~至–—]\s*\d+)*\s*周|\d+\s*[-~至–—]\s*\d+(?:\s*[,，]\s*\d+(?:\s*[-~至–—]\s*\d+)*)*\s*周(?:\s*[\(（]?[单双]周?[\)）]?)?)/;
    var secRe = /(\d{1,2})\s*[-~至–—]\s*(\d{1,2})\s*节/;
    var singleSecRe = /第?\s*(\d{1,2})\s*节/;

    var allEls = doc.querySelectorAll('div, td, li, a');
    var matched = [];
    for (var k = 0; k < allEls.length; k++) {
      var el = allEls[k];
      var rect = el.getBoundingClientRect();
      if (rect.width < 18 || rect.height < 18) continue;
      var txt = (el.innerText || el.textContent || '').trim();
      if (txt.length < 8 || txt.length > 260) continue;
      if (!weekRe.test(txt) || (!secRe.test(txt) && !singleSecRe.test(txt))) continue;
      matched.push({ el: el, rect: rect, txt: txt });
    }
    // Keep only innermost elements (exclude wrappers that contain another matched element)
    var leaves = matched.filter(function(item) {
      return !matched.some(function(other) {
        return other.el !== item.el && item.el.contains(other.el);
      });
    });

    var seen = {};
    leaves.forEach(function(item) {
      var centerX = (item.rect.left + item.rect.right) / 2;
      var day = null;
      var bestDist = 1e9;
      for (var d = 0; d < bestGroup.length; d++) {
        var col = bestGroup[d];
        if (centerX >= col.left - 6 && centerX <= col.right + 6) {
          day = col.day;
          break;
        }
        var colCenter = (col.left + col.right) / 2;
        var dist = Math.abs(centerX - colCenter);
        if (dist < bestDist) { bestDist = dist; day = col.day; }
      }
      if (!day) return;

      var lines = item.txt.split(/\n+/).map(clean).filter(Boolean);
      var weekIdx = -1, secIdx = -1;
      for (var li = 0; li < lines.length; li++) {
        if (weekIdx === -1 && weekRe.test(lines[li])) weekIdx = li;
        if (secIdx === -1 && secRe.test(lines[li])) secIdx = li;
      }
      if (secIdx === -1) {
        for (var li2 = 0; li2 < lines.length; li2++) {
          if (singleSecRe.test(lines[li2]) && !/第\d+周/.test(lines[li2])) { secIdx = li2; break; }
        }
      }
      if (weekIdx === -1 || secIdx === -1) return;

      var weeksMatch = lines[weekIdx].match(weekRe);
      var weeks = weeksMatch ? clean(weeksMatch[0]) : parseWeeks(item.txt);
      var sm = lines[secIdx].match(secRe);
      var startSec = 1, endSec = 2;
      if (sm) {
        startSec = parseInt(sm[1], 10);
        endSec = parseInt(sm[2], 10);
      } else {
        var ssm = lines[secIdx].match(singleSecRe);
        if (ssm) { startSec = parseInt(ssm[1], 10); endSec = startSec; }
      }

      var headerLimit = Math.min(weekIdx, secIdx);
      var beforeLines = lines.slice(0, headerLimit);
      var name = '';
      var teacher = '';
      if (beforeLines.length === 1) {
        var only = beforeLines[0];
        // Handle wrapped line where teacher* may be concatenated after course code
        var splitMatch = only.match(/^(.+?_\d{1,3})\s+(.+\*)$/);
        if (splitMatch) { name = splitMatch[1]; teacher = splitMatch[2]; }
        else name = only;
      } else if (beforeLines.length >= 2) {
        teacher = beforeLines[beforeLines.length - 1];
        name = beforeLines.slice(0, beforeLines.length - 1).join('');
        // Clean teacher line if it actually looks like part of the course name
        if (teacher.indexOf('*') === -1 && (teacher.length > 8 || /[()（）]/.test(teacher))) {
          name = beforeLines.join('');
          teacher = '';
        }
      }
      // Clean trailing class numbers like "_01", "_13", "_47" and teacher asterisks "*"
      name = clean(name).replace(/_\d{1,3}$/, '').replace(/\*+$/, '');
      teacher = clean(teacher).replace(/\*+$/, '');
      if (isGarbageCourseName(name)) return;

      var locLines = lines.slice(Math.max(weekIdx, secIdx) + 1);
      var loc = clean(locLines.join(''));
      var key = name + '|' + day + '|' + startSec + '|' + endSec + '|' + weeks + '|' + loc;
      if (seen[key]) return;
      seen[key] = true;
      out.push({ name: name, teacher: teacher, location: loc, dayOfWeek: day, startSection: startSec, endSection: endSec, weeks: weeks });
    });
    return out;
  }

  function parseUrpCourseList(doc, scheduledNames) {
    var out = [];
    var tables = doc.querySelectorAll('table');
    tables.forEach(function(t) {
      var headText = clean((t.rows[0] && t.rows[0].innerText) || '');
      if (!/课程名/.test(headText) && !/教学班/.test(headText)) return;
      for (var r = 1; r < t.rows.length; r++) {
        var cells = t.rows[r].cells;
        if (!cells || cells.length < 3) continue;
        var rowText = clean(t.rows[r].innerText || '');
        if (!rowText || rowText.length < 3) continue;
        var nameCol = 0, teacherCol = -1, creditCol = -1;
        for (var hc = 0; hc < t.rows[0].cells.length; hc++) {
          var ht = clean(t.rows[0].cells[hc].innerText || '');
          if (/课程名/.test(ht)) nameCol = hc;
          else if (/教师/.test(ht)) teacherCol = hc;
          else if (/学分/.test(ht)) creditCol = hc;
        }
        var name = clean((cells[nameCol] && cells[nameCol].innerText) || '').replace(/_\d{1,3}$/, '');
        if (!name || scheduledNames[name]) continue;
        var teacher = teacherCol >= 0 && cells[teacherCol] ? clean(cells[teacherCol].innerText).replace(/\*+$/, '') : '';
        var credits = creditCol >= 0 && cells[creditCol] ? parseFloat(cells[creditCol].innerText) || 0 : 0;
        out.push({ name: name, teacher: teacher, credits: credits, note: '教务全部课程清单（未排时间）' });
        scheduledNames[name] = true;
      }
    });
    return out;
  }

  var docs = collectDocs(window, []);
  var sectionTimes = [];
  var currentWeek = null;
  var semesterName = null;
  for (var i = 0; i < docs.length; i++) {
    var doc = docs[i];
    if (sectionTimes.length === 0) {
      var st = extractSectionTimes(doc);
      if (st.length > 0) sectionTimes = st;
    }
    if (currentWeek === null) {
      var meta = extractSemesterMeta(doc);
      if (meta.currentWeek !== null) currentWeek = meta.currentWeek;
      if (meta.semesterName) semesterName = meta.semesterName;
    }
    if (mode === 'urp' || (mode === 'auto' && results.length === 0)) {
      var g = parseGeometricBlocks(doc);
      if (g.length > 0) { results = results.concat(g); if (mode === 'urp') break; }
    }
    if (mode === 'new_zf' || (mode === 'auto' && results.length === 0)) {
      var a = parseNewZf(doc);
      if (a.length > 0) { results = results.concat(a); if (mode === 'new_zf') break; }
    }
    if (mode === 'old_zf' || (mode === 'auto' && results.length === 0)) {
      var oz = parseOldZf(doc);
      if (oz.length > 0) { results = results.concat(oz); if (mode === 'old_zf') break; }
    }
    if (mode === 'shuwei' || (mode === 'auto' && results.length === 0)) {
      var sw = parseShuwei(doc);
      if (sw.length > 0) { results = results.concat(sw); if (mode === 'shuwei') break; }
    }
    if (mode === 'qiangzhi' || (mode === 'auto' && results.length === 0)) {
      var b = parseQiangZhi(doc);
      if (b.length > 0) { results = results.concat(b); if (mode === 'qiangzhi') break; }
    }
    if (results.length === 0) {
      var c = parseTableHeuristic(doc);
      if (c.length > 0) results = results.concat(c);
    }
    if (results.length === 0) {
      var d = parseModernFrameworkGrid(doc);
      if (d.length > 0) results = results.concat(d);
    }
    var u = parseUnscheduledBlocks(doc);
    if (u.length > 0) unscheduled = unscheduled.concat(u);
  }
  var scheduledNames = {};
  results.forEach(function(r) { scheduledNames[r.name] = true; });
  for (var j = 0; j < docs.length; j++) {
    var urpList = parseUrpCourseList(docs[j], scheduledNames);
    if (urpList.length > 0) unscheduled = unscheduled.concat(urpList);
  }

  return JSON.stringify({
    courses: results,
    unscheduled: unscheduled,
    sectionTimes: sectionTimes,
    currentWeek: currentWeek,
    semesterName: semesterName
  });
})();
"""
}
