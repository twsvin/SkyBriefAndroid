# 晴報 SkyBrief (Android v1.3)

使用 **Kotlin + Jetpack Compose + Material 3** 打造的原生 Android 沉浸式天氣與新聞資訊查詢工具。無需任何 API Key，開箱即可運作。

## 主要功能

- **沉浸式全屏動態天氣背景**
  - 原生程序化 5 層 domain-warped fBm 體積雲（帶向陽光影、零邊緣方框、遠／中／近三層視差緩慢飄移）
  - 依即時天氣與日夜自動切換：晴朗白天、星空夜晚、多雲、下雨、雷暴閃電、迷霧、飄雪
  - 開放式主溫度舞台＋半透明磨砂玻璃儀表層＋懸浮膠囊底部導覽列
- **GPS 分區精準定位（如將軍澳）**
  - 開啟 App 自動以 GPS 經緯度定位所在分區，內建三層反地理編碼（Android `Geocoder` → BigDataCloud 繁中 API → 香港 40+ 分區座標對照表）
  - 支援快速切換預設城市（香港、台北、東京、新加坡、倫敦、紐約）及全球城市中英文搜尋
- **完整氣象與空氣質素指標（Open-Meteo Weather & Air Quality API）**
  - 未來 24 小時平滑溫度曲線與逐小時預報、未來 7 天溫度區間預報
  - 日出日落太陽軌跡弧線、日照時長與日出／日落倒數
  - 海平面與地表氣壓（260° 氣壓計弧形儀表）、風速／陣風／中文 16 方位羅盤
  - US AQI 空氣質素光譜條、PM2.5、PM10
  - 即時與今日最高 UV 光譜條、濕度與露點溫度、能見度（km）、雲量（%）、目前與今日累計雨量（mm）
- **香港實時天氣動態桌面 Icon 與小工具**
  - 內置 7 款專屬天氣動態桌面圖示（`<activity-alias>` + `WorkManager` 每 30 分鐘背景同步）
  - 支援 App 內一鍵釘選「即時天氣」桌面小工具（顯示目前定位地區、氣溫、天氣圖示、濕度與氣壓）
- **即時新聞（Google News 繁體中文 RSS）**
  - 分類篩選（焦點、科技、財經、國際）、關鍵字即時篩選、底部預覽卡片、跳轉瀏覽器閱讀全文與系統分享

## 開發環境需求

- Android Studio Ladybug (2024.2) 或更新版本
- JDK 17+
- Android SDK 35（Min SDK 26 / Android 8.0）

## 建置與測試指令

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

Debug APK 輸出位置：`app/build/outputs/apk/debug/app-debug.apk`
