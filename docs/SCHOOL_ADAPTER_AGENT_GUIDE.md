# AI Agent 学校教务导入适配指南（School Adapter Agent Guide）

本指南专为 **AI Agent / 贡献者** 设计，用于快速为任意高校新增或修复「琉课（GlintSchedule）」的教务系统一键导入适配器。

---

## 1. 注册表文件位置与 Schema

所有内置学校定义位于：
```text
app/src/main/assets/schools/school_registry.json
```

顶层为 JSON 数组，每个元素符合 `SchoolEntry` 结构：

```json
{
  "id": "hbu",
  "name": "河北大学",
  "shortNames": ["河大", "HBU"],
  "pinyin": "hebeidaxue hbdx",
  "systemType": "qiangzhi",
  "portalUrl": "https://zhjw.hbu.edu.cn/",
  "desktopUa": true,
  "notes": "登录教务进入个人课表页后点击一键提取",
  "providerJs": null,
  "parserJs": null,
  "timerJs": null
}
```

### 字段说明

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `id` | ✅ | 唯一小写 ID（建议用学校英文简称或域名缩写，如 `hbu`、`thu`） |
| `name` | ✅ | 学校全称（如 `河北大学`） |
| `shortNames` | 推荐 | 常用简称/英文缩写数组（如 `["河大", "HBU"]`），用于搜索匹配 |
| `pinyin` | 推荐 | 全拼 + 首字母缩写（空格分隔，如 `"hebeidaxue hbdx"`） |
| `systemType` | ✅ | `auto` / `new_zf` / `old_zf` / `qiangzhi` / `shuwei` / `urp` / `kingosoft` / `aischedule` / `custom` |
| `portalUrl` | ✅ | 学校教务系统登录入口或统一身份认证入口 URL |
| `desktopUa` | 可选 | `true` 表示默认使用桌面版 User-Agent（大多数教务网页推荐 `true`） |
| `notes` | 可选 | 展示给用户的简短操作提示（例如“进入【我的课表】后点击提取”） |
| `providerJs` | 条件 | 当 `systemType` 为 `aischedule` 时必填；为 `custom` 时可省略 |
| `parserJs` | 条件 | 当 `systemType` 为 `aischedule` 或 `custom` 时必填 |
| `timerJs` | 可选 | 小爱 `AISchedule` 规范中的 `scheduleTimer()` 脚本（用于同步作息时间） |

---

## 2. 支持的三种适配方式（按推荐顺序）

### 方式 A：复用内置教务解析器（最快，推荐优先尝试）
只要学校使用的是标准版常见教务系统，**无需手写 JS**，直接填写 `systemType` 和 `portalUrl` 即可：
- `new_zf`：新版正方教务（`#kbgrid_table_0` / `.timetable_con`）
- `old_zf`：旧版正方教务（`#Table1`）
- `qiangzhi`：强智教务（`#kbtable` / `.kbcontent`）
- `shuwei`：树维 / 金智教务（`#manualArrangeCourseTable`）
- `urp`：URP 教务
- `kingosoft`：青果教务（自动穿透嵌套 iframe）
- `auto`：自动智能识别（依次尝试已知教务特征 + 启发式表格扫描）

### 方式 B：编写小爱课程表 `AISchedule` 兼容脚本（生态最广）
琉课内置了自研 `AISchedule` 运行时（支持 `loadTool('AIScheduleTools')`、轻量版 `cheerio` / `$` DOM 查询、`AIScheduleAlert/Confirm/Prompt/Select`）。可直接复用开源社区已有的小爱课程表脚本！

标准模板：

```javascript
// providerJs
async function scheduleHtmlProvider() {
  // 如果页面使用 iframe，请先定位对应 frame 的 document
  const el = document.querySelector('#kbgrid_table_0') || document.querySelector('table');
  return el ? el.outerHTML : document.body.innerHTML;
}

// parserJs
function scheduleHtmlParser(html) {
  const $ = cheerio.load(html);
  const result = [];
  // 每条课程对象格式：
  // {
  //   name: "高等数学",
  //   position: "教三-204",      // 琉课自动映射为 location
  //   teacher: "张老师",
  //   day: 1,                   // 1=周一 .. 7=周日
  //   sections: [1, 2],         // 数字数组，1起始
  //   weeks: [1,2,3,4,5,6,7,8]  // 数字数组，单双周必须展开
  // }
  // 如没有 day 或 sections，琉课会自动归入「未排时间课程」而不是丢弃！
  return result;
}

// timerJs（可选）
async function scheduleTimer() {
  return {
    totalWeek: 20,
    startSemester: '', // 毫秒时间戳字符串，可留空
    sections: [
      { section: 1, startTime: '08:00', endTime: '08:45' },
      { section: 2, startTime: '08:55', endTime: '09:40' }
    ]
  };
}
```

### 方式 C：琉课原生 `custom` 脚本
直接返回标准化 JSON（支持同时输出常规课程与未排时间课程）：

```javascript
// parserJs（直接作为函数体执行，需要 return）
return {
  courses: [
    {
      name: "操作系统",
      teacher: "陈老师",
      location: "信息楼-302",
      dayOfWeek: 3,
      startSection: 3,
      endSection: 4,
      weeks: "1-16周(双)" // 也支持 weekList: [2,4,6,...]
    }
  ],
  unscheduled: [
    {
      name: "毕业实习",
      teacher: "王老师",
      credits: 2,
      note: "第17-18周集中实践"
    }
  ]
};
```

---

## 3. Agent 适配排查清单（常见踩坑）

1. **嵌套 iframe / frame**：青果、旧正方、部分强智把课表放在 iframe 内；先递归遍历 `window.frames`（同源情况下可访问 `frame.document`）。
2. **SSO 统一身份认证跳转**：`portalUrl` 应填写用户能顺畅完成登录并进入教务的入口 URL（HTTPS 优先；若学校仅支持 HTTP，琉课已配置 `usesCleartextTraffic="true"`）。
3. **单双周与不连续周次**：`AISchedule` 的 `weeks` **必须是展开后的整数数组**，如 `1-15单` → `[1,3,5,...,15]`；不要返回 `"1-15单"` 字符串（琉课 `custom` 格式则同时支持字符串 `weeks` 与数组 `weekList`）。
4. **节次跨度**：`sections` 必须连续展开（如 `[1, 2, 3]`），避免只写 `[1, 3]`。
5. **未排时间课程 / 实践课 / 网课**：教务课表下方常见“实践课程 / 未安排时间课程”表格，请解析到 `unscheduled` 数组（或在 AISchedule 输出中令 `day: 0, sections: []`），避免用户漏掉网课或课程设计。
6. **避免隐私与硬编码**：严禁在脚本中硬编码任何学号、密码、Cookie、Token 或将用户数据发送到第三方服务器。

---

## 4. 验证步骤（每次新增或修改后必跑）

1. 检查 `app/src/main/assets/schools/school_registry.json` 是否为合法 UTF-8 JSON，且无重复 `id`。
2. 运行单元测试（`SchoolRegistryTest` 会自动校验真实 `school_registry.json`）：
   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-21"
   .\gradlew.bat testDebugUnitTest
   ```
3. 提交 PR 时附上：学校名称、教务系统类型、已脱敏测试说明（是否包含单双周/连堂/未排时间课程）。
