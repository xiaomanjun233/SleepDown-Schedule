# 快速开始

本仓库所有内建模块（`:app`、`:sleepdown-coui`、`:sleepdown-backdrop`、`:schedule-domain`、`:agent-runtime`、`:coloros-wakeup-proxy`、`:benchmark`）均随仓提供，克隆后无需外部补丁目录即可直接构建。

## 环境要求

- **JDK**：Java 17（Windows 本地开发默认路径 `D:\Android studio\JDK`）
- **Android SDK** 需要 `platform-tools` 和 [各模块使用的平台](compatibility.md)，可用 `sdkmanager "platforms;android-36" "platforms;android-37.0" "platforms;android-37.2"` 安装。
- **Python 3.10+** 运行仓库检查，**Node.js 24** 运行教务脚本测试。两组测试都只需要标准库。
- **Gradle** 使用仓库内置的 Wrapper。分发包和 SharedViewKit 的[校验范围](../architecture/privacy-and-security.md)分别由 Wrapper 属性和 Gradle 校验文件定义。

完整版本与系统能力门槛见 [兼容要求](compatibility.md)。

## 克隆与基础检查

~~~bash
git clone https://github.com/xiaomanjun233/SleepDown-Schedule.git
cd SleepDown-Schedule

# 架构边界、双语资源与脚本单测
python3 scripts/check_architecture.py
python3 scripts/check_localization.py
python3 scripts/check_repository.py
python3 -m unittest discover -s scripts/tests -p 'test_*.py'
node --test scripts/tests/*.cjs
~~~

## 本地构建与测试

### Windows（PowerShell，推荐入口）

仓库提供 `scripts/Invoke-AndroidBuild.ps1` 自动配置 D 盘 Gradle 缓存（`D:\gradle-home`）与短临时路径（`D:/sd-tmp`），避免 Windows 长路径与 C 盘空间耗尽：

~~~powershell
$env:JAVA_HOME='D:\Android studio\JDK'

# 编译 Debug APK（无需 Release 签名）
.\scripts\Invoke-AndroidBuild.ps1 :app:assembleDebug --console=plain --no-parallel --max-workers=2

# 普通源码 PR 运行 :ciVerify。完整检查使用 :ciCheck，额外组装 Debug APK
.\scripts\Invoke-AndroidBuild.ps1 :ciCheck --continue --console=plain --no-parallel --max-workers=2
python .github/scripts/test_summary.py

# 仅编译 Release Kotlin（无需签名，用于快速校验 Kotlin/Compose 编译）
.\scripts\Invoke-AndroidBuild.ps1 :app:compileReleaseKotlin --console=plain --no-parallel --max-workers=2
~~~

### Linux / macOS / CI

以下为完整检查，复现普通源码 PR 时将 `:ciCheck` 换成 `:ciVerify`。

~~~bash
bash ./gradlew :ciCheck -Psleepdown.useMavenMirrors=false --continue --console=plain --no-daemon --no-parallel --max-workers=2
python3 .github/scripts/test_summary.py
~~~

> [!TIP]
> 国内网络默认启用阿里云 Maven 镜像；在 GitHub Actions 或海外环境请传 `-Psleepdown.useMavenMirrors=false`。

## Release 签名与真机安装

- **Release 签名**：签名证书与凭据位于仓库外，通过 Gradle 属性或环境变量 `SLEEPDOWN_RELEASE_STORE_FILE`、`SLEEPDOWN_RELEASE_STORE_PASSWORD`、`SLEEPDOWN_RELEASE_KEY_ALIAS`、`SLEEPDOWN_RELEASE_KEY_PASSWORD` 传入。正式发布构建命令：
  ~~~powershell
  $env:JAVA_HOME='D:\Android studio\JDK'
  .\scripts\Invoke-AndroidBuild.ps1 :app:assembleRelease --console=plain --no-parallel --max-workers=2
  ~~~
- **ADB 覆盖安装**：优先复用 `scripts/Invoke-Adb.ps1`（固定 Android SDK `adb.exe` 与 `5038` 端口）；无设备时检查 `5037` 及本机在线 USB / 无线调试端点，再显式指定 `-P <端口> -s <设备>` 执行 `install -r`。
