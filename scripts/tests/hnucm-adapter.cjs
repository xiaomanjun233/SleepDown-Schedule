// Synthetic HNUCM adapter regression; no accounts, tokens, or school data are stored here.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname,
  '../../app/src/main/assets/edu_builtin_adapters/resources/HNUCM/hnucm_01.js'), 'utf8');
const API = 'https://jwxt.hnucm.edu.cn/hnzyydxhd/';
const modes = [
  { mrms: '0', kbjcmsid: 'dongtang-mode', kbjcmsmc: '东塘校区上课时间' },
  { mrms: '0', kbjcmsid: 'xiangyin-mode', kbjcmsmc: '湘阴校区上课时间' },
  { mrms: '1', kbjcmsid: 'hanpu-mode', kbjcmsmc: '含浦校区上课时间' }
];
const range = (first, last) => Array.from({ length: last - first + 1 }, (_, i) => first + i);

function syntheticTimetable() {
  const a = {
    courseName: '合成课程甲', teacherName: '教师甲', location: '教学楼A101',
    classTime: '10102', weekNoteDetail: '101,102', weekDay: '1',
    classWeek: '1-2,4-16', classWeekDetails: ',1,2,4,5,6,7,8,9,10,11,12,13,14,15,16,',
    startTime: '08:00', endTIme: '09:30', jx0408id: 'synthetic-a'
  };
  const duplicate = { ...a, classWeek: '3,20', classWeekDetails: ',3,20,' };
  const b = {
    courseName: '合成课程乙', teacherName: '教师乙', location: '实验楼B203',
    classTime: '3030405', weekNoteDetail: '303,304,305', weekDay: '3',
    classWeek: '3-5', classWeekDetails: ',3,4,5,', startTime: '09:40', endTIme: '12:00'
  };
  const c = {
    courseName: '合成课程丙', teacherName: '教师丙', location: '教学楼C301',
    classTime: '4101112', weekDay: '4', classWeek: '1-9单', classWeekDetails: '',
    startTime: '19:00', endTIme: '21:20'
  };
  const d = {
    courseName: '合成课程丁', teacherName: '教师丁', location: '体育场',
    classTime: '7060708', weekNoteDetail: 'invalid', weekDay: '7',
    classWeek: '2-8', classWeekDetails: ',2,4,6,8,', startTime: '20:40', endTIme: '22:10'
  };
  const days = Array.from({ length: 7 }, () => []);
  days[0] = [[a], [duplicate]];
  days[2] = [[b]];
  days[3] = [[c]];
  days[6] = [[d]];
  return { days, b };
}

function jsonResponse(body, status = 200) {
  return { ok: status >= 200 && status < 300, status, json: async () => body };
}

async function runScenario(options = {}) {
  const fixture = syntheticTimetable();
  if (options.dropBClock) {
    delete fixture.b.startTime;
    delete fixture.b.endTIme;
  }
  const state = {
    calls: [], saves: [], alerts: [], selections: [], toasts: [], notify: 0,
    selection: options.selection,
    confirm: options.confirm,
    failSave: options.failSave,
    expired: Boolean(options.expired)
  };
  const bridge = {
    async showSingleSelection(title, itemsJson, defaultIndex) {
      const items = JSON.parse(itemsJson);
      state.selections.push({ title, items, defaultIndex });
      if (state.selection !== undefined) return state.selection;
      return defaultIndex;
    },
    async showAlert(title, content, confirmText) {
      state.alerts.push({ title, content, confirmText });
      if (title === '导入失败') return true;
      return state.confirm !== false;
    },
    async savePresetTimeSlots(json) {
      state.saves.push({ method: 'savePresetTimeSlots', data: JSON.parse(json) });
      return state.failSave !== 'savePresetTimeSlots';
    },
    async saveCourseConfig(json) {
      state.saves.push({ method: 'saveCourseConfig', data: JSON.parse(json) });
      return state.failSave !== 'saveCourseConfig';
    },
    async saveImportedCourses(json) {
      state.saves.push({ method: 'saveImportedCourses', data: JSON.parse(json) });
      return state.failSave !== 'saveImportedCourses';
    }
  };
  const native = {
    showToast(message) { state.toasts.push(message); },
    notifyTaskCompletion() { state.notify += 1; }
  };
  const sessionStorage = {
    getItem(key) { return key === 'Token' ? (options.token || 'synthetic-token') : null; }
  };
  const win = { shiguangBridgePromise: bridge, shiguangBridge: native, sessionStorage, localStorage: null };
  const location = {
    href: 'https://jwxt.hnucm.edu.cn/hnzyydx/#/login',
    origin: 'https://jwxt.hnucm.edu.cn',
    hostname: 'jwxt.hnucm.edu.cn'
  };
  win.location = location;
  win.window = win;
  const context = vm.createContext({
    window: win, location, sessionStorage, URL, URLSearchParams,
    fetch: async (url, init = {}) => {
      state.calls.push({ url, ...init });
      if (url === 'https://jwxt.hnucm.edu.cn/hnzyydx/serverconfig.json') {
        assert.equal(init.method, 'GET');
        assert.equal(init.credentials, 'include');
        return jsonResponse({ ApiUrl: API, title: '湖南中医药大学' });
      }
      assert.ok(url.startsWith(API), 'unexpected endpoint: ' + url);
      assert.equal(init.method, 'POST');
      assert.equal(init.credentials, 'include');
      if (state.expired) {
        return jsonResponse({ code: '401', Msg: '非法访问：/student/curriculum', data: '' }, 500);
      }
      assert.equal(init.headers.token, options.token || 'synthetic-token');
      const parsed = new URL(url);
      const route = parsed.pathname.slice(new URL(API).pathname.length);
      if (route === 'Get_sjkbms') return jsonResponse({ code: 1, msg: 'success', data: modes });
      if (route === 'currentTerm') return jsonResponse({ code: '1', data: [{ semesterId: '2026-2027-1', semesterName: '2026-2027-1' }] });
      if (route === 'teachingWeek') return jsonResponse({ code: '1', data: range(1, 20).map(week => ({ week: String(week) })) });
      if (route === 'student/curriculum') {
        assert.equal(parsed.searchParams.get('kbjcmsid'), 'hanpu-mode');
        if (parsed.searchParams.get('week') === 'all') {
          return jsonResponse({ code: '1', Msg: 'success~', data: [{ item: fixture.days, date: [] }] });
        }
        assert.equal(parsed.searchParams.get('week'), '1');
        return jsonResponse({ code: '1', Msg: 'success~', data: [{ item: Array.from({ length: 7 }, () => []), date: [{ mxrq: '2026-09-02' }] }] });
      }
      throw new Error('unexpected route: ' + route);
    }
  });
  await vm.runInContext(source, context);
  return state;
}

(async () => {
  const main = await runScenario();
  assert.equal(main.notify, 1);
  assert.equal(main.alerts.filter(alert => alert.title === '导入失败').length, 0);
  assert.deepEqual(main.selections.map(item => [item.title, item.items.length, item.defaultIndex]), [['选择校区作息', 3, 2]]);
  assert.equal(main.saves[0].method, 'saveCourseConfig');
  assert.deepEqual(main.saves[0].data, {
    semesterStartDate: '2026-08-31', semesterTotalWeeks: 20,
    defaultClassDuration: 40, defaultBreakDuration: 10, firstDayOfWeek: 1
  });
  assert.equal(main.saves[1].method, 'saveImportedCourses');
  const courses = main.saves[1].data;
  assert.equal(courses.length, 4, 'same-course records merge by attributes, while a different teacher/location stays separate');
  const a = courses.find(course => course.name === '合成课程甲');
  assert.deepEqual(a, {
    name: '合成课程甲', teacher: '教师甲', position: '教学楼A101', day: 1,
    startSection: 1, endSection: 2, weeks: [...range(1, 16), 20],
    isCustomTime: true, customStartTime: '08:00', customEndTime: '09:30'
  });
  const b = courses.find(course => course.name === '合成课程乙');
  assert.deepEqual(b, {
    name: '合成课程乙', teacher: '教师乙', position: '实验楼B203', day: 3,
    startSection: 3, endSection: 5, weeks: [3, 4, 5],
    isCustomTime: true, customStartTime: '09:40', customEndTime: '12:00'
  });
  const c = courses.find(course => course.name === '合成课程丙');
  assert.deepEqual([c.day, c.startSection, c.endSection, c.weeks, c.customStartTime, c.customEndTime],
    [4, 10, 12, [1, 3, 5, 7, 9], '19:00', '21:20']);
  const d = courses.find(course => course.name === '合成课程丁');
  assert.deepEqual([d.day, d.startSection, d.endSection, d.weeks, d.customStartTime, d.customEndTime],
    [7, 6, 8, [2, 4, 6, 8], '20:40', '22:10']);
  assert.match(main.alerts[0].content, /2026-2027-1/);
  assert.match(main.alerts[0].content, /含浦校区上课时间/);
  assert.match(main.alerts[0].content, /4 条排课记录/);
  assert.match(main.alerts[0].content, /2026-08-31/);
  assert.equal(main.calls.filter(call => call.url.includes('student/curriculum') && call.url.includes('week=all')).length, 1,
    'the whole semester is fetched in one all-week request');

  const fallback = await runScenario({ dropBClock: true });
  assert.equal(fallback.notify, 1);
  assert.deepEqual(fallback.saves.map(save => save.method),
    ['savePresetTimeSlots', 'saveCourseConfig', 'saveImportedCourses']);
  assert.equal(fallback.saves[0].data.length, 12);
  assert.deepEqual(fallback.saves[0].data[0], { number: 1, startTime: '08:00', endTime: '08:40' });
  assert.deepEqual(fallback.saves[0].data[11], { number: 12, startTime: '20:40', endTime: '21:20' });
  const fallbackB = fallback.saves[2].data.find(course => course.name === '合成课程乙');
  assert.equal(fallbackB.startSection, 3);
  assert.equal(fallbackB.endSection, 5);
  assert.equal('isCustomTime' in fallbackB, false);
  assert.match(fallback.alerts[0].content, /缺少明确钟点/);

  const cancelSelect = await runScenario({ selection: null });
  assert.equal(cancelSelect.notify, 0);
  assert.equal(cancelSelect.saves.length, 0);
  assert.equal(cancelSelect.toasts.at(-1), '用户取消了导入');
  assert.equal(cancelSelect.calls.some(call => call.url.includes('student/curriculum')), false);

  const cancelConfirm = await runScenario({ confirm: false });
  assert.equal(cancelConfirm.notify, 0);
  assert.equal(cancelConfirm.saves.length, 0);
  assert.equal(cancelConfirm.toasts.at(-1), '用户取消了导入');
  assert.equal(cancelConfirm.alerts.length, 1);

  const expired = await runScenario({ expired: true });
  assert.equal(expired.notify, 0);
  assert.equal(expired.saves.length, 0);
  assert.equal(expired.alerts.length, 1);
  assert.equal(expired.alerts[0].title, '导入失败');
  assert.match(expired.alerts[0].content, /登录已失效/);

  const saveFailure = await runScenario({ failSave: 'saveImportedCourses' });
  assert.equal(saveFailure.notify, 0);
  const saveFailureAlert = saveFailure.alerts.find(alert => alert.title === '导入失败');
  assert.ok(saveFailureAlert);
  assert.match(saveFailureAlert.content, /课程保存失败/);
  assert.match(saveFailureAlert.content, /可能已部分更新/);

  console.log('HNUCM adapter synthetic tests passed: main flow, week/section parsing, custom times, merge, preset fallback, cancellation, expired login, save failure.');
})().catch(error => { console.error(error); process.exitCode = 1; });
