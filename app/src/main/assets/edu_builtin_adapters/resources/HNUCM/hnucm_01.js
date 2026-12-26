/**
 * 湖南中医药大学移动教务（hnzyydxhd）课表导入，使用拾光 Bridge 协议。
 *
 * 登录页：https://jwxt.hnucm.edu.cn/hnzyydx/#/login
 * 数据流：当前登录页 sessionStorage.Token → 当前学期 / 校区作息 / 整学期课表 → 预览。
 */
(async () => {
    const bridge = window.shiguangBridgePromise;
    const native = window.shiguangBridge;
    const maxWeeks = 60;
    const defaultWeeks = 20;
    // 含浦校区作息仅作教务缺钟点时的回退；正常课程直接使用接口返回的首尾钟点。
    const hanpuFallbackTimes = [
        ["08:00", "08:40"], ["08:50", "09:30"], ["09:40", "10:20"],
        ["10:30", "11:10"], ["11:20", "12:00"], ["14:00", "14:40"],
        ["14:50", "15:30"], ["15:40", "16:20"], ["16:30", "17:10"],
        ["19:00", "19:40"], ["19:50", "20:30"], ["20:40", "21:20"]
    ];
    const asText = value => String(value ?? "").trim();

    if (window.__hnucmImportRunning) return;
    window.__hnucmImportRunning = true;

    function readToken() {
        for (const storage of [window.sessionStorage, window.localStorage]) {
            if (!storage) continue;
            for (const key of ["Token", "token", "access_token", "Access-Token"]) {
                try {
                    const token = asText(storage.getItem(key));
                    if (token) return token;
                } catch (ignored) {}
            }
        }
        try {
            const userInfo = JSON.parse(window.sessionStorage?.getItem("userInfo") || "null");
            const token = asText(userInfo?.token);
            if (token) return token;
        } catch (ignored) {}
        throw new Error("请先登录湖南中医药大学移动教务，进入课程表页面后再点击导入。");
    }

    async function resolveApiRoot() {
        const override = asText(window.__hnucmApiRoot);
        if (override) return override.endsWith("/") ? override : override + "/";
        try {
            const configUrl = new URL("serverconfig.json", location.href).href;
            const response = await fetch(configUrl, { method: "GET", credentials: "include", cache: "no-store" });
            if (response && response.ok) {
                const config = await response.json();
                const apiUrl = asText(config?.ApiUrl);
                if (apiUrl) return apiUrl.endsWith("/") ? apiUrl : apiUrl + "/";
            }
        } catch (ignored) {}
        return new URL("/hnzyydxhd/", location.origin).href;
    }

    async function request(token, apiRoot, route, params, label, { allowMissingData = false } = {}) {
        const url = new URL(route.replace(/^\/+/, ""), apiRoot);
        for (const [key, value] of Object.entries(params || {})) {
            if (value !== undefined && value !== null) url.searchParams.set(key, String(value));
        }
        const failure = label + "读取失败，请检查网络后重试。";
        let response;
        try {
            response = await fetch(url.href, {
                method: "POST",
                credentials: "include",
                cache: "no-store",
                headers: { token, Accept: "application/json" }
            });
        } catch (ignored) {
            throw new Error(failure);
        }
        let result = null;
        try { result = await response.json(); } catch (ignored) {}
        const code = asText(result?.code ?? result?.errCode);
        const message = asText(result?.Msg ?? result?.msg ?? result?.message ?? result?.errMsg);
        if (["401", "403", "-1"].includes(code) || (code !== "1" && /登录|未授权|过期|非法访问|token/i.test(message))) {
            throw new Error("登录已失效，请重新登录教务系统后再导入。");
        }
        if (!response.ok) throw new Error(label + "读取失败（HTTP " + response.status + "），请稍后重试。");
        if (code && code !== "1") throw new Error(message || failure);
        if (Array.isArray(result)) return result;
        if (Array.isArray(result?.data)) return result.data;
        if (allowMissingData && code === "1" && result?.data == null) return [];
        throw new Error(label + "返回格式异常，请稍后重试。");
    }

    async function choose(label, options, defaultIndex = 0) {
        if (!options.length) throw new Error("教务系统未返回可选" + label + "。");
        if (options.length === 1) return options[0];
        const index = await bridge.showSingleSelection("选择" + label, JSON.stringify(options.map(option => option.name)), defaultIndex);
        if (index === null || index === undefined || index < 0) return null;
        if (!Number.isInteger(index) || !options[index]) throw new Error("所选项目无效，请重新导入。");
        return options[index];
    }

    function parseWeeks(item) {
        const weeks = new Set();
        const expression = asText(item?.classWeekDetails) || asText(item?.classWeek);
        if (!expression) return [];
        for (const raw of expression.split(/[,，、;；]/)) {
            const part = asText(raw);
            if (!part) continue;
            const match = part.match(/^(?:第\s*)?(\d+)\s*周?(?:\s*[-~～–—至]\s*(?:第\s*)?(\d+)\s*周?)?\s*(?:[（(]?\s*([单双])\s*周?\s*[)）]?)?$/);
            if (!match) throw new Error("课表包含无法识别的课程周次：" + part);
            const first = Number(match[1]);
            const last = Number(match[2] ?? first);
            const parity = match[3];
            if (first < 1 || last < first || last > maxWeeks) throw new Error("课表包含无效的课程周次。");
            for (let week = first; week <= last; week++) {
                if (!parity || week % 2 === (parity === "单" ? 1 : 0)) weeks.add(week);
            }
        }
        return [...weeks].sort((a, b) => a - b);
    }

    function readSectionCodes(item) {
        const details = asText(item?.weekNoteDetail).split(/[,，]/).map(asText).filter(Boolean);
        const explicit = [];
        let allParsed = details.length > 0;
        for (const raw of details) {
            const match = raw.match(/^([1-7])(\d{2})$/);
            const section = match ? Number(match[2]) : 0;
            if (!match || section < 1 || section > 30) { allParsed = false; break; }
            explicit.push(Number(match[1]) * 100 + section);
        }
        if (allParsed) return [...new Set(explicit)].sort((a, b) => a - b);

        const match = asText(item?.classTime).match(/^([1-7])((?:\d{2})+)$/);
        if (!match) return [];
        const day = Number(match[1]);
        const sections = (match[2].match(/\d{2}/g) || []).map(Number).filter(section => section >= 1 && section <= 30);
        return [...new Set(sections)].sort((a, b) => a - b).map(section => day * 100 + section);
    }

    function readTime(value) {
        const match = asText(value).match(/^(\d{1,2}):(\d{2})(?::\d{2})?$/);
        if (!match || Number(match[1]) > 23 || Number(match[2]) > 59) return null;
        return Number(match[1]) * 60 + Number(match[2]);
    }

    function formatTime(minutes) {
        return String(Math.floor(minutes / 60)).padStart(2, "0") + ":" + String(minutes % 60).padStart(2, "0");
    }

    function parseCourse(item) {
        const name = asText(item?.courseName);
        if (!name) throw new Error("课表包含缺少课程名的排课记录。");
        const weeks = parseWeeks(item);
        if (!weeks.length) throw new Error("课表包含缺少周次的排课记录：" + name);
        const codes = readSectionCodes(item);
        if (!codes.length) throw new Error("课表包含无法识别节次的排课记录：" + name);

        const runs = [];
        for (const code of codes) {
            const day = Math.floor(code / 100);
            const section = code % 100;
            const last = runs[runs.length - 1];
            if (last?.day === day && last.endSection + 1 === section) {
                last.endSection = section;
            } else {
                runs.push({ day, startSection: section, endSection: section });
            }
        }

        const start = readTime(item?.startTime);
        const end = readTime(item?.endTIme ?? item?.endTime);
        const time = runs.length === 1 && start !== null && end !== null && start < end ? [start, end] : null;
        const position = asText(item?.location) || asText(item?.classroomName) || asText(item?.buildingName);
        return runs.map(run => ({
            name,
            teacher: asText(item?.teacherName),
            position,
            day: run.day,
            startSection: run.startSection,
            endSection: run.endSection,
            weeks,
            time
        }));
    }

    function exportCourses(courses) {
        const merged = new Map();
        for (const { weeks, time, ...entry } of courses) {
            if (time) {
                const [start, end] = time.map(formatTime);
                Object.assign(entry, { isCustomTime: true, customStartTime: start, customEndTime: end });
            }
            const key = JSON.stringify(entry);
            if (!merged.has(key)) merged.set(key, { entry, weeks: new Set() });
            for (const week of weeks) merged.get(key).weeks.add(week);
        }
        return [...merged.values()]
            .map(({ entry, weeks }) => ({ ...entry, weeks: [...weeks].sort((a, b) => a - b) }))
            .sort((a, b) => a.day - b.day || a.startSection - b.startSection || a.endSection - b.endSection || a.name.localeCompare(b.name, "zh-CN"));
    }

    function collectCourses(value, output) {
        if (Array.isArray(value)) {
            for (const child of value) collectCourses(child, output);
            return;
        }
        if (!value || typeof value !== "object") return;
        if (asText(value.courseName)) {
            output.push(value);
            return;
        }
        for (const key of ["item", "courses"]) {
            if (value[key] != null) collectCourses(value[key], output);
        }
    }

    function startOfSemester(firstWeek) {
        const dates = (Array.isArray(firstWeek) ? firstWeek : [])
            .flatMap(block => Array.isArray(block?.date) ? block.date : [])
            .map(day => asText(day?.mxrq).match(/^\d{4}-\d{2}-\d{2}/)?.[0])
            .filter(Boolean)
            .sort();
        for (const value of dates) {
            const date = new Date(value + "T00:00:00Z");
            if (Number.isNaN(date.getTime()) || date.toISOString().slice(0, 10) !== value) continue;
            date.setUTCDate(date.getUTCDate() - (date.getUTCDay() + 6) % 7);
            return date.toISOString().slice(0, 10);
        }
        return null;
    }

    async function save(method, data, label) {
        try {
            if (await bridge[method](JSON.stringify(data)) === true) return;
        } catch (ignored) {}
        throw new Error(label + "保存失败，请重新导入。");
    }

    let saving = false;
    try {
        if (asText(location.hostname).toLowerCase() !== "jwxt.hnucm.edu.cn") {
            throw new Error("请打开湖南中医药大学移动教务，并在登录后导入。");
        }
        const token = readToken();
        const apiRoot = await resolveApiRoot();
        const get = (route, params, label, options) => request(token, apiRoot, route, params, label, options);

        const termRows = await get("currentTerm", {}, "当前学期", { allowMissingData: true }).catch(() => []);
        const modes = await get("Get_sjkbms", {}, "校区列表");
        const campuses = [];
        const seen = new Set();
        for (const mode of modes) {
            const id = asText(mode?.kbjcmsid);
            if (!id || seen.has(id)) continue;
            seen.add(id);
            campuses.push({ id, name: asText(mode?.kbjcmsmc || mode?.kbjcmc) || id, isDefault: asText(mode?.mrms) === "1" });
        }
        if (!campuses.length) campuses.push({ id: "", name: "默认课表", isDefault: true });
        const defaultIndex = Math.max(0, campuses.findIndex(campus => campus.isDefault));
        const campus = await choose("校区作息", campuses, defaultIndex);
        if (!campus) {
            native.showToast("用户取消了导入");
            return;
        }

        native.showToast("正在读取教务课表…");
        const modeQuery = { kbjcmsid: campus.id };
        const [timetableRows, firstWeekRows, calendarRows] = await Promise.all([
            get("student/curriculum", { ...modeQuery, week: "all" }, "整学期课表"),
            get("student/curriculum", { ...modeQuery, week: "1" }, "第一周日期", { allowMissingData: true }).catch(() => []),
            get("teachingWeek", {}, "教学周", { allowMissingData: true }).catch(() => [])
        ]);

        const courseItems = [];
        for (const block of timetableRows) {
            if (!block || (block.item != null && !Array.isArray(block.item))) throw new Error("教务课表数据格式异常。");
            (block.item || []).forEach(day => collectCourses(day, courseItems));
        }
        const courses = courseItems.flatMap(item => parseCourse(item));
        if (!courses.length) throw new Error("当前学期所选校区没有可导入的排课记录，请确认校区作息后重试。");

        const numberedWeeks = calendarRows.map(row => Number(row?.week ?? row)).filter(Number.isInteger);
        const teachingWeeks = Math.max(calendarRows.length, ...numberedWeeks);
        const totalWeeks = courses.reduce((latest, course) => Math.max(latest, course.weeks[course.weeks.length - 1]), teachingWeeks || defaultWeeks);
        if (totalWeeks > maxWeeks) throw new Error("教务系统返回的教学周数无效。");
        const semesterStartDate = startOfSemester(firstWeekRows);
        const config = {
            semesterStartDate,
            semesterTotalWeeks: totalWeeks,
            defaultClassDuration: 40,
            defaultBreakDuration: 10,
            firstDayOfWeek: 1
        };
        const imported = exportCourses(courses);
        const needsFallback = courses.some(course => !course.time);
        const fallbackTimes = needsFallback && asText(campus.name).includes("含浦") ? hanpuFallbackTimes : null;
        const fallbackSlots = fallbackTimes?.map(([startTime, endTime], index) => ({ number: index + 1, startTime, endTime }));

        const termName = asText(termRows[0]?.semesterName || termRows[0]?.semesterId);
        const summary = [
            termName ? "学期：" + termName : "",
            "校区作息：" + campus.name,
            "共 " + imported.length + " 条排课记录，覆盖 " + totalWeeks + " 个教学周。",
            semesterStartDate ? "第一周周一：" + semesterStartDate : "未获取到开学日期，导入后请在课表设置中确认。"
        ].filter(Boolean);
        if (fallbackSlots) summary.push("缺少明确钟点的课程按含浦校区默认作息显示。");
        if (!await bridge.showAlert("确认导入课表", summary.join("\n"), "导入")) {
            native.showToast("用户取消了导入");
            return;
        }

        saving = true;
        if (fallbackSlots) await save("savePresetTimeSlots", fallbackSlots, "校区作息");
        await save("saveCourseConfig", config, "学期配置");
        await save("saveImportedCourses", imported, "课程");
        native.showToast("已导入 " + imported.length + " 条排课记录。");
        native.notifyTaskCompletion();
    } catch (error) {
        const detail = saving ? "\n目标课表可能已部分更新。" : "";
        const message = asText(error?.message) || "未知错误";
        await bridge.showAlert("导入失败", message + detail, "确定").catch(() => {});
    } finally {
        delete window.__hnucmImportRunning;
    }
})();
