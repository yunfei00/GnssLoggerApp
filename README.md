# GNSS Data Logger

面向自动化长时间测试的 Android GNSS 数据采集应用。应用在后台通过前台服务持续监听位置、`GnssStatus`、NMEA 与 Raw GNSS Measurements，将每个采集会话写入多份 CSV，并支持通过 UI、**adb broadcast** 或应用内广播更新当前测试场景名称。

## 功能概述

- 前台服务（`location` 类型）保障后台采集。
- `LocationManager` + `LocationListener` 获取经纬度、海拔、精度、速度与方位。
- `GnssStatus.Callback` 获取可见卫星、参与定位卫星、星座、SVID、C/N0、方位角、仰角等。
- `OnNmeaMessageListener` 记录原始 NMEA 句子。
- `GnssMeasurementsEvent.Callback` 记录 Raw GNSS Measurements。
- 高精度 1 秒定位请求，启动后先预热，精度达标后再正式写入轨迹点。
- 实时 `flush` 的多 CSV 写入，降低异常退出时的数据丢失。
- 广播：`ACTION_START_LOGGING` / `ACTION_STOP_LOGGING`。
- 主界面展示状态、场景、GNSS 精度、Fix 状态、NMEA 完整性、文件生成状态、卫星表格、写入计数、分享/保存入口与配置项。

## 权限说明

| 权限 | 用途 |
|------|------|
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | 卫星状态与位置 |
| `ACCESS_BACKGROUND_LOCATION` | 长时间后台采集（建议「始终允许」） |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | 前台服务（含定位类型，Android 10+） |
| `POST_NOTIFICATIONS` | 通知栏展示采集状态（Android 13+） |
| `WRITE_EXTERNAL_STORAGE` | 仅 `maxSdkVersion=28` 声明，兼容 Android 9 及以下保存到公共下载目录；Android 10+ 通过 MediaStore 保存 |
| `INTERNET` / `ACCESS_NETWORK_STATE` | 轨迹地图模式加载 OpenStreetMap 瓦片 |

## 手动使用

1. 安装 APK 后打开应用，授予通知（若系统要求）、定位及（建议）后台定位。
2. 设置文件名前缀、测试场景标签、是否按日期建子目录，以及是否记录 NMEA / Raw GNSS。
3. 点击 **开始采集**：出现前台通知后进入预热状态；可退回桌面或锁屏继续采集。
4. PC 测试场景边界通过协议 v1 写入 events.jsonl。
5. 当 `accuracy_m <= 20m` 时自动进入正式记录；如果 30 秒仍未达标，会继续记录并提示当前精度较差。
6. 点击 **停止采集**：关闭写入并结束前台服务；下次开始会生成新的 `session_id` 与新 CSV 文件。
7. 停止采集后会生成 CSV、标准 NMEA 和 KML，并在界面显示 `location.csv`、`satellites.csv`、`standard.nmea`、`track.kml` 的生成状态和本次统计。
8. 点击 **查看本次轨迹** 可在 App 内查看本次轨迹；轨迹查看页支持自绘 **轨迹图** 与基于 osmdroid/OpenStreetMap 的 **地图** 两种模式。
9. 点击 **加载轨迹文件** 可同时加载多个 `*_location.csv` 或 `*_track.kml`，用于对比多条运动轨迹。
10. 点击 **分享本次数据** 可通过系统分享面板把本次 CSV、标准 `*.nmea` 与 `*_track.kml` 发送到电脑或其它应用。
11. 点击 **保存到下载目录** 可将本次文件复制到 `Download/GnssLogger/<session_name>/`。
12. 点击 **清理历史数据** 可在二次确认后删除历史采集文件；采集中会禁止清理，避免误删正在写入的数据。

CSV 默认目录（与 Android 应用专属外部目录一致）：

`/sdcard/Android/data/com.example.gnsslogger/files/gnss/`（可按配置再分子目录 `YYYYMMDD/`）

## adb 控制

### Windows 自动化采集

协议 v1 通过 Android shell 专用 Provider 提供采集、状态、事件、时钟和只读导出。
场景边界写入 `events.jsonl`，由上位机通过 Android 单调时钟关联卫星 CSV。
卫星状态 CSV 在自动化模式的位置列留空。Raw 默认记录，NMEA 由测试计划显式启用。

```powershell
$serial = 'YOUR_ADB_SERIAL'
adb -s $serial shell content call --uri content://com.example.gnsslogger.gnss_test --method capabilities
```

完整会话通过 [Windows 上位机](https://github.com/yunfei00/gnss-cn0-test-tool)运行。
测试手机已有不同签名 APK 时，执行 `gradlew.bat assembleDebug -PgnssTestSideBySide`，
使用包名 `com.example.gnsslogger.gnsstest` 的并装调试版。

### 普通采集广播

```powershell
$serial = 'YOUR_ADB_SERIAL'
adb -s $serial shell am broadcast -n com.example.gnsslogger/.GnssCommandReceiver -a com.example.gnsslogger.ACTION_START_LOGGING
adb -s $serial shell am broadcast -n com.example.gnsslogger/.GnssCommandReceiver -a com.example.gnsslogger.ACTION_STOP_LOGGING
```

每个会话默认生成：

- `*_location.csv`：定位轨迹，包含经纬度、海拔、速度、精度、质量等级与当时卫星摘要。
- `*_satellites.csv`：卫星状态，包含每颗卫星的 C/N0、方位角、仰角、`used_in_fix` 与每帧 `used_in_fix_count`。
- `*_nmea.csv`：带时间戳、设备信息、会话 ID 与 `message` 字段的 NMEA CSV 日志（开启 NMEA 记录时生成）。
- `*.nmea`：标准纯文本 NMEA 文件，每行只有一条以 `$` 开头的 NMEA 语句，可用于 GSS7000 等需要标准 NMEA 输入的工具。
- `*_raw.csv`：GNSS Raw Measurement（开启 Raw 记录时生成）。
- `*_track.kml`：基于 `*_location.csv` 生成的 Google Earth Pro 轨迹文件。

停止采集时，App 会自动根据 `*_nmea.csv` 生成同会话前缀的标准 `*.nmea`，并根据 `*_location.csv` 生成同名前缀的 `*_track.kml`。例如：

- `session_20260513_153000_location.csv`
- `session_20260513_153000_nmea.csv`
- `session_20260513_153000.nmea`
- `session_20260513_153000_track.kml`

标准 `*.nmea` 文件不是 CSV：不会写入 `timestamp_ms`、`device_model`、`session_id` 等字段，也不会写入 CSV 表头；每一行只保留 `message` 字段中的 NMEA 语句本身。

停止采集后，App 会提示 CSV、标准 NMEA 和 KML 的生成结果。点击 **分享本次数据** 时会分享本次 `*_raw.csv`、`*.nmea`、`*_location.csv`、`*_track.kml`、`*_satellites.csv` 与 `*_nmea.csv`；如果标准 NMEA 或 KML 文件不存在，App 会尝试分别根据 `*_nmea.csv` 或 `*_location.csv` 重新生成。点击 **保存到下载目录** 时会把这些文件复制到：

`Download/GnssLogger/<session_name>/`

`*_track.kml` 可直接用 Google Earth Pro 打开，导入方式为：**文件 -> 打开 -> 选择 `*_track.kml`**。

## 轨迹查看

App 内置轨迹查看页，支持两类数据源：

- `*_location.csv`：直接读取定位轨迹点，并展示点数、距离、平均精度等摘要。
- `*_track.kml`：读取 Google Earth Pro 轨迹文件中的坐标点。

轨迹查看页可以一次加载多个文件，每个文件作为一个图层显示，可单独勾选显示/隐藏。显示模式包括：

- **轨迹图**：离线自绘轨迹，不依赖网络，适合快速确认轨迹形状。
- **地图**：基于 osmdroid + OpenStreetMap 显示轨迹、起点和终点，适合结合道路和地理背景查看。

加载多条轨迹时，第一条轨迹作为偏移基准；后续每条轨迹会显示相对首条轨迹的平均偏移、P95 偏移和最大偏移，偏移距离按轨迹点到参考轨迹折线的最近距离计算。

## 定位质量判断

App 会按定位精度写入 `quality` 字段，并在首页显示中文质量：

| accuracy_m | quality | 界面显示 |
|------|------|------|
| `<= 5m` | `excellent` | 优秀 |
| `<= 10m` | `good` | 良好 |
| `<= 20m` | `fair` | 一般 |
| `> 20m` | `poor` | 较差 |

正式记录时会跳过无效定位点：经纬度为空、`0,0`、没有 `accuracy_m`、或 `accuracy_m > 100m`。如果 `used_in_fix_count` 长时间为 0，界面会提示当前未形成稳定 GNSS Fix；如果 NMEA 只有 GSV 而没有 GGA/RMC/GSA，界面会提示缺少完整定位解算 NMEA。

测试建议：

- 采集前预热 30~60 秒。
- 等 `accuracy_m` 降到 10~20m 后再正式记录。
- GSS7000 测试时确认手机已经稳定 Fix，并关注 `used_in_fix_count`、平均 CN0 与 NMEA GGA/RMC/GSA 是否出现。

## CSV 字段说明

### `*_satellites.csv`

`timestamp_ms,timestamp_iso,elapsed_realtime_nanos,device_model,android_version,package_version,session_id,provider,latitude,longitude,altitude,accuracy,speed,bearing,satellite_count,used_in_fix_count,constellation_type,constellation_name,svid,cn0_dbhz,elevation_deg,azimuth_deg,used_in_fix,carrier_frequency_hz,baseband_cn0_dbhz,has_almanac,has_ephemeris`

- 同一帧 `GnssStatus` 回调内所有卫星共享相同的 `timestamp_ms` / `timestamp_iso`。
- 无定位点时经纬度等可为空。
- `constellation_name`：`GPS` / `SBAS` / `GLONASS` / `QZSS` / `BEIDOU` / `GALILEO` / `IRNSS` / `UNKNOWN`。
- `carrier_frequency_hz`：Android 8+（API 26）起在硬件支持时填写。
- `baseband_cn0_dbhz`：Android 11（API 30）起在支持时填写。

### `*_raw.csv`

`timestamp_ms,timestamp_iso,elapsed_realtime_nanos,device_model,android_version,package_version,session_id,clock_time_nanos,clock_full_bias_nanos,clock_bias_nanos,clock_bias_uncertainty_nanos,clock_drift_nanos_per_second,clock_drift_uncertainty_nanos_per_second,hardware_clock_discontinuity_count,constellation_type,constellation_name,svid,time_offset_nanos,state,received_sv_time_nanos,received_sv_time_uncertainty_nanos,cn0_dbhz,pseudorange_rate_mps,pseudorange_rate_uncertainty_mps,accumulated_delta_range_state,accumulated_delta_range_m,accumulated_delta_range_uncertainty_m,carrier_frequency_hz,baseband_cn0_dbhz,automatic_gain_control_db,snr_db,multipath_indicator`

- 同一帧 Raw GNSS 回调内所有 measurement 共享相同的 `clock_*` 字段。
- 设备或芯片不支持的字段为空。

### `*_nmea.csv`

`timestamp_ms,timestamp_iso,elapsed_realtime_nanos,device_model,android_version,package_version,session_id,nmea_timestamp_ms,message`

- `message` 保留原始 NMEA 句子内容。
- `nmea_timestamp_ms` 来自 Android NMEA 回调。

### `*_location.csv`

`timestamp_ms,timestamp_iso,provider,latitude,longitude,altitude_m,speed_mps,bearing_deg,accuracy_m,vertical_accuracy_m,speed_accuracy_mps,bearing_accuracy_deg,elapsed_realtime_nanos,scene,quality,satellite_count,used_in_fix_count,average_cn0_dbhz`

- `quality` 基于 `accuracy_m` 写入：`excellent` / `good` / `fair` / `poor`。
- `satellite_count`、`used_in_fix_count`、`average_cn0_dbhz` 是写入该定位点时最近一次卫星状态摘要。

## 与自动化测试平台集成

1. 安装固定包名 `com.example.gnsslogger` 的构建产物。
2. 首次建议通过 UI 完成权限授权；无人值守可在支持设备上使用 `adb shell pm grant` 授予运行时权限（视 ROM 策略而定）。
3. 旧广播用于普通采集。Windows 测试使用 shell 专用协议 v1 的会话和事件标记。
4. 拉取 `Android/data/com.example.gnsslogger/files/gnss/` 下 CSV 与自动化框架对齐时间轴与用例 ID。
5. 也可以通过 App 内 **分享本次数据** 或 **保存到下载目录** 导出当前会话文件。

## CI 与发布

仓库包含 GitHub Actions workflow：

- 向任意分支提交或打开 PR 时，自动执行 `lintDebug`、`testDebugUnitTest`、`assembleDebug`、`assembleRelease`。
- 推送 tag 时，自动创建 GitHub Release，并上传构建出的 APK。
- 若未配置签名密钥，release 包会以 `app-release-unsigned.apk` 形式上传；debug 包始终可用于内部安装验证。

如需生成已签名 release APK，请在 GitHub 仓库的 **Settings > Secrets and variables > Actions** 中添加：

| Secret | 说明 |
|------|------|
| `ANDROID_KEYSTORE_BASE64` | release keystore 文件的 Base64 内容 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 密码 |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key 密码 |

创建 tag 并触发发布：

```bash
git tag v1.0.0
git push origin v1.0.0
```

## 工程与构建

- Kotlin + Android Gradle Plugin 8.x，`minSdk` 26，`targetSdk` 35。
- 编译：`./gradlew :app:assembleDebug`（Windows 使用 `gradlew.bat`）。

### 删除指定自动化会话

新增可选 v1 `delete_run` 能力：仅 shell 调用，参数为完整运行 UUID，只删除已 STOPPED 且非活动的协议会话目录；返回 DELETED 与 run ID。上位机必须先完整导出校验并由用户确认。普通采集历史及其他运行不受影响；旧客户端兼容。

### 自动化 GNSS 冷启动（待真机验收）

协议 v1 capabilities 新增 `start_options`，包含 `cold_start`。上位机在新测试会话的 start 参数中显式带该标记时，服务在开始 GNSS 采集前请求 `LocationManager.sendExtraCommand(GPS_PROVIDER, "delete_aiding_data", null)`，并记录 `cold_start_status=REQUESTED` 及时间。重复 start 同一 UUID 不重复清除；已有采集任务拒绝冲突启动；旧上位机、普通手动采集默认不清除。请求异常或被拒绝则停止本次启动。Android 返回值不能证明芯片/厂商 HAL 已实际删除全部辅助数据，需实机验证。该功能不清除历史采集日志、不获取 Root。
