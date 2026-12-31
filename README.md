# Weather (Android v1.54)

> 簡潔純粹的原生 Android 天氣應用程式（Application ID 維持 `com.skybrief.app`，可直接覆蓋舊版升級）。

📲 **手機一鍵安裝網頁**：<https://twsvin.github.io/SkyBriefAndroid/>

使用 **Kotlin + Jetpack Compose + Material 3** 打造的原生 Android 純天氣應用程式。以 Living Sky 沉浸式實時天空為舞台，無需任何 API Key，開箱即可運作。

## 主要功能

- **Living Sky 沉浸式全屏天空引擎**
  - 原生程序化 5 層 domain-warped fBm 體積雲（帶向陽光影、零邊緣方框、遠／中／近三層隨滾動視差漂移）
  - 依當地時間與即時天氣呈現日出、日間、黃昏、夜晚（含星空）、晴天、多雲、雨絲粒子、雷暴閃電、迷霧、飄雪
  - 動態配色系統跟隨天色切換（晴天暖金、雨天灰藍、夜晚深藍紫），自動調整對比度遮罩確保文字清晰
  - 支援溫度 count-up 動畫與天空交叉淡入；App 退入背景、省電模式或系統「減少動畫」時自動暫停動畫保效能
- **「今日一句」本地廣東話智能簡報**
  - 100% 本地規則即時分析 Open-Meteo 數據，將落雨時間、氣溫升跌、風速陣風與紫外線高峰化成一句自然廣東話出門建議
- **24 小時互動時間滑桿（Time Scrubber）**
  - 拖動或點擊 24 小時時間軸，主頁 Hero 溫度、天氣狀況與 Living Sky 天色即時預覽該時段；標示落雨區間與日出／日落位置，一鍵「而家」即刻返回目前天氣
- **未來 7 天天空色帶預報**
  - 每日左側以該日天氣專屬天空漸變色帶呈現，右側採用統一溫度刻度對齊的橫向溫差條
- **GPS 分區精準定位與完整大氣數據**
  - 三層反地理編碼（Android `Geocoder` → BigDataCloud → 香港 40+ 分區座標對照表），失敗自動 fallback 香港
  - 日出日落弧線、氣壓計、風速／陣風／16 方位羅盤、US AQI／PM2.5／PM10、UV、濕度露點、能見度、雲量與雨量
- **Living Sky 桌面小工具、動態圖示與 App 內更新檢查**
  - 7 款天氣動態桌面圖示（`<activity-alias>` + `WorkManager` 每 30 分鐘背景同步）與 Living Sky 毛玻璃小工具
  - 設定頁「關於」區支援手動檢查 GitHub Releases 最新版本，App 啟動時靜默檢查一次

## 更新日誌

### v1.54 (versionCode 11)
- **修復首啟約 1 秒閃退／彈返桌面**：加入動態圖示前景保護（`DynamicWeatherIconManager` 僅於離開前景後先切換 alias）、為 `HongKongWeatherSyncWorker` 定期排程加入 30 分鐘初始延遲與安全 fallback，並於 Android 15 模擬器驗證乾淨安裝與覆蓋升級首次冷啟動零閃退
- **全球城市名稱統一繁體中文**：搜尋與加入任何城市即時自動簡轉繁（支援 Android ICU 繁簡轉換＋港台地名修正表＋離線字表），升級後亦自動將舊版已儲存簡體城市名轉為繁體（如赫爾辛基、奧斯陸）
- **新增長按刪除城市功能**：城市清單支援持久化保存，長按非 GPS 城市 chip 彈出確認框即可刪除並永久生效；GPS 目前位置受保護不可刪除
- **修復桌面小工具細尺寸切字**：新增響應式多尺寸 Widget 排版（Android 12+ `SizeF` 響應式 `RemoteViews`＋`onAppWidgetOptionsChanged`），最細 1 行高採用精簡橫向版面完整顯示溫度與天氣狀況唔切字，2 行以上保留完整毛玻璃濕度／氣壓版面

### v1.53 (versionCode 10)
- **修復首啟閃退／自動彈返桌面問題**：修正首次冷啟動時背景 `HongKongWeatherSyncWorker` 立即切換動態桌面圖示並停用正在運行嘅 `ClearDay` alias、導致系統關閉前景視窗嘅問題；改為前景保護（只喺離開 App 至背景後先切換圖示）並為定期同步加入 30 分鐘初始延遲與錯誤 fallback

### v1.52 (versionCode 9)
- **移除氣象圖分頁**：刪除底部導航列、氣象圖頁面及相關圖磚／快取程式碼，開啟 App 即直接進入全屏 Living Sky 天氣主頁，設定入口維持於主頁右上角

### v1.51 (versionCode 8)
- 氣象圖底圖與雷達疊層優化

### v1.5 (versionCode 7)
- **更名為「Weather」**：全面統一 App 顯示名、全部 7 款動態圖示 activity-alias 標籤及桌面小工具名稱為 `Weather`（維持 `com.skybrief.app` 與原簽名，可直接覆蓋升級）

### v1.4 (versionCode 6)
- **純粹天氣體驗**：全面移除所有新聞／RSS 程式碼與分頁，主頁全屏呈現沉浸式天氣
- **Living Sky 視覺大改版**：日出／日間／黃昏／夜晚天色演算、滾動視差、動態強調色、自動對比遮罩、溫度 count-up 與省電／減少動畫節能
- **新增 24 小時時間滑桿（Time Scrubber）** 與 **「今日一句」廣東話智能簡報**
- **升級 7 日預報「天空色帶」**、**桌面小工具毛玻璃外觀** 與 **App 內更新檢查**

## 開發環境需求

- Android Studio Ladybug (2024.2) 或更新版本
- JDK 17+
- Android SDK 35（Min SDK 26 / Android 8.0）

## 建置與測試指令

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Debug APK 輸出位置：`app/build/outputs/apk/debug/app-debug.apk`（發佈檔名：`Weather-v1.54.apk`）
