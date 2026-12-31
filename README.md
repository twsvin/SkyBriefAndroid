# Weather (Android v1.51)

> 簡潔純粹的原生 Android 天氣應用程式（Application ID 維持 `com.skybrief.app`，可直接覆蓋舊版升級）。

📲 **手機一鍵安裝網頁**：<https://twsvin.github.io/SkyBriefAndroid/>

使用 **Kotlin + Jetpack Compose + Material 3** 打造的原生 Android 純天氣應用程式。以 Living Sky 沉浸式實時天空與互動雷達氣象圖為核心，無需任何 API Key，開箱即可運作。

## 主要功能

- **Living Sky 沉浸式全屏天空引擎**
  - 原生程序化 5 層 domain-warped fBm 體積雲（帶向陽光影、零邊緣方框、遠／中／近三層隨滾動視差漂移）
  - 依當地時間與即時天氣呈現日出、日間、黃昏、夜晚（含星空）、晴天、多雲、雨絲粒子、雷暴閃電、迷霧、飄雪
  - 動態配色系統跟隨天色切換（晴天暖金、雨天灰藍、夜晚深藍紫），自動調整對比度遮罩確保文字清晰
  - 支援溫度 count-up 動畫與天空交叉淡入；App 退入背景、省電模式或系統「減少動畫」時自動暫停動畫保效能
- **即時互動氣象圖（RainViewer + 淺色簡約底圖）**
  - 採用免 API key 淺色簡約底圖（Esri World Light Gray Base）＋頂層透明雙語地名標籤（World Light Gray Reference），雷達雨區預設 85% 不透明度疊於底圖與標籤之間，雙指縮放流暢並內置 64 MB 磁碟快取
  - 每次進入自動從 RainViewer 公開 API 取得過去約 2 小時最新雷達動畫（支援衛星雲圖自動偵測顯示）
  - 支援動畫播放／暫停、預載前後圖磚、Frame 間平滑 Crossfade 過渡、香港時間（HKT）標示、時間軸拖拉、透明度調節與高倍率 Overzoom（超過原生 zoom 7 仍保持清晰疊圖不留白）
  - 內置「返去我位置」定位按鈕與地圖位置標點，附完整 RainViewer 與 OpenStreetMap 來源標示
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

### v1.51 (versionCode 8)
- **氣象圖底圖與雷達視覺優化**：改用淺色簡約無標籤底圖（Esri World Light Gray Base）配搭置頂透明地名標籤層（World Light Gray Reference），消除標準地圖雜亂色彩並確保地名永遠清晰壓喺雷達雨區之上；雷達預設透明度提升至 85%（仍可自由滑桿調節）

### v1.5 (versionCode 7)
- **更名為「Weather」**：全面統一 App 顯示名、全部 7 款動態圖示 activity-alias 標籤及桌面小工具名稱為 `Weather`（維持 `com.skybrief.app` 與原簽名，可直接覆蓋 v1.4 升級）
- **新增「氣象圖」分頁**：全新可縮放拖移嘅互動地圖引擎（OpenStreetMap 官方底圖 + 64 MB 磁碟快取）配搭 RainViewer 實時雷達（及有數據時自動顯示衛星雲圖），支援預載與 Crossfade 動畫播放、香港時間軸、透明度調節、Zoom 7+ Overzoom、用家位置標點與一鍵「返去我位置」、斷網重試保護與來源標示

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

Debug APK 輸出位置：`app/build/outputs/apk/debug/app-debug.apk`（發佈檔名：`Weather-v1.51.apk`）
