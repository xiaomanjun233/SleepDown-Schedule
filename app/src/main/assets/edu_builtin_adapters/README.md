# 随包补充教务适配器

本目录是 SleepDown 自有的补充目录，不修改内嵌的 `shiguang_warehouse-main` 上游快照。

- `school_index.pb` 是运行时实际读取的协议 v2 索引；`index/root_index.yaml` 与 `resources/<folder>/adapters.yaml` 是便于维护和向上游提交的源文件。
- `ShiguangWarehouse.loadAdapters()` 会把这里解析出的适配器与官方目录合并；若官方目录已有相同的 `school.id + adapterId`，始终使用官方项。
- 补充适配器的 `warehouseGeneration` 固定为 `builtin-adapters-v1`，`resolveScript()` 据此直接读取 `resources/<relativePath>`，不会访问远端脚本地址，因此不会被目录或脚本刷新覆盖。
- 当前包含：`HNUCM` / `HNUCM_01`（湖南中医药大学移动教务，见 `resources/HNUCM/hnucm_01.js`）。

修改 YAML 或同目录资源后，在本目录重新生成索引（需要本机 Python、PyYAML 与 protobuf）：

```powershell
python ..\shiguang_warehouse-main\scripts\build_data.py
```

生成后运行仓库的 `node scripts/tests/hnucm-adapter.cjs` 与 Robolectric `BuiltinEduAdaptersTest`。接口、数据格式与验证范围见 `docs/reports/2026-12-27-hnucm-edu-adapter.md`。

