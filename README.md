# FZ Print

FZ Print एक सीधा Android प्रिंट ऐप है — NokoPrint जैसी सरल होम स्क्रीन, प्रिंटर चुनने की सुविधा, प्रीव्यू और प्रिंट सेटिंग्स। यह **Wi-Fi (AirPrint/IPP, IPPS, raw 9100 और LPD)**, **Windows/SMB share**, **Bluetooth SPP** और **HP LaserJet M1005 OTG USB** पर प्रिंट करता है। कोई अकाउंट, क्लाउड या विज्ञापन नहीं; दस्तावेज़ डिवाइस पर ही रहते हैं।

## मुख्य बात

- NokoPrint जैसी होम स्क्रीन: **Documents**, **Photos and images**, **Web pages**, **Clipboard** और हाल में खोली गई फ़ाइलों की **Recent** सूची।
- ऊपर नीली **प्रिंटर बार**: चुना हुआ प्रिंटर, USB स्थिति और प्रिंटर बदलने का विकल्प।
- Wi-Fi प्रिंटर अपने आप खोजे जाते हैं (`_ipp._tcp`, `_ipps._tcp`, `_pdl-datastream._tcp` और `_printer._tcp`); चाहें तो IPP, raw, LPD, SMB या Bluetooth प्रिंटर मैन्युअल भी जोड़ सकते हैं।
- प्रिंट से पहले **प्रीव्यू** और NokoPrint जैसी सेटिंग्स: Copies (1–99), Pages, Reverse order, Paper size, Custom size, Color, Double-sided, Orientation, Quality, Media type, Scaling, Margins और Photo layout (1/2/4/6/9 प्रति पेज)।
- **प्रीव्यू अब पेपर के असली अनुपात में**: A4, A5, Letter, Legal, 4×6, custom और landscape बदलते ही सफ़ेद पेज का आकार भी बदलता है। पेज पर **tap** करके full-screen zoom खोलें — pinch से zoom, drag से move और double-tap से reset।
- **USB rendering अपने आप**: फ़ोटो और image वाले पेजों के लिए Floyd–Steinberg halftoning, साफ़ text वाले पेजों के लिए crisp threshold। पुराना "USB darkness" स्लाइडर हटा दिया गया है; default tone neutral है, इसलिए Aadhaar/ID photos अब black blob नहीं बनतीं।
- **PDF password**: एन्क्रिप्टेड PDF का पासवर्ड माँगकर PDFBox से खोला जाता है; फिर सामान्य प्रीव्यू/प्रिंट होता है।
- **Save as PDF**: प्रीव्यू स्क्रीन से चुने हुए पेज/क्रम के साथ PDF सुरक्षित कर सकते हैं।
- **Web pages**: ऐप के अंदर पेज खुलता है और स्थानीय रूप से PDF बनाकर प्रिंट होता है; पेज किसी सर्वर पर नहीं भेजा जाता।
- **Clipboard**: कॉपी किए हुए टेक्स्ट को सीधे प्रिंट कर सकते हैं।
- किसी भी ऐप से **Share → FZ Print** करके सीधे प्रिंट स्क्रीन खोल सकते हैं (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)।
- **Android Print menu**: Settings → Printing में **FZ Print** को एक बार ON करने के बाद Chrome, Photos, Office और किसी भी ऐप के Print dialog में **HP LaserJet M1005** दिखता है — ऐप अलग से खोलने की ज़रूरत नहीं।
- IPP प्रिंटर की **status, queued jobs और ink/toner levels** देख सकते हैं।

## इस्तेमाल

1. ऊपर नीली प्रिंटर बार दबाएँ।
2. **Wi-Fi प्रिंटर** अपने आप दिखते हैं। न दिखें तो **Add printer** से AirPrint/IPP, direct socket 9100, LPD, SMB या Bluetooth चुनें।
3. **HP LaserJet M1005** OTG केबल से जोड़ें और प्रिंटर चालू करें; पहली बार Android USB अनुमति दें।
4. होम से Documents, Photos, Web pages या Clipboard चुनें — या Recent से कोई फ़ाइल दोबारा खोलें।
5. प्रीव्यू में सेटिंग्स जाँचें और **Print** दबाएँ।

### Android Print menu (किसी भी ऐप से)

1. पहली बार: **Settings → Printing** (कुछ फ़ोन में **Connection & sharing → Printing**) खोलें।
2. **FZ Print — HP LaserJet M1005** को ON करें, फिर उसी row पर **tap** करें। अंदर printer list में **HP LaserJet M1005** दिखेगा। Android की top-level Printing list में सिर्फ़ print services दिखती हैं; printer हर service के अंदर होता है।
3. अब Chrome, Photos, Gmail, Office या किसी भी ऐप में **Print** दबाएँ, printer dropdown से **All printers** खोलें और **HP LaserJet M1005** चुनें। M1005 USB से जुड़ा और चालू होना चाहिए।
4. पहली जॉब पर Android USB अनुमति माँग सकता है — **Allow** करें। अगर अनुमति न मिले, तो FZ Print खोलकर एक बार प्रिंटर कनेक्ट करें, फिर दोबारा प्रिंट करें।
5. USB न मिलने पर भी **HP LaserJet M1005** destination सूची में रहता है, बस unavailable/grey दिखता है। केबल लगाते ही वह अपने आप available हो जाता है।
6. MIUI/HyperOS जैसे कुछ फ़ोन background service से USB permission dialog नहीं दिखाते। ऐसे में FZ Print → **Android Print menu** → **कनेक्ट करें** से एक बार अनुमति दें; उसके बाद system Print सीधा चलेगा।
7. अगर FZ Print ON होने पर भी destination न दिखे, तो ऐप को एक बार खोलें और MIUI/HyperOS में autostart/background permission दें; फिर Print dialog दोबारा खोलें।

ऐप के अंदर वाला प्रीव्यू और paper/render settings सबसे ज़्यादा नियंत्रण देते हैं। System Print menu सीधा रास्ता है: वहाँ Android का अपना preview दिखता है और जॉब PDF के रूप में FZ Print को मिलती है, जिसे वही USB XQX pipeline प्रिंट करती है।

**ज़रूरी:** Android का built-in **System printing service** (Default Print Service/Mopria) सिर्फ़ Wi-Fi/network IPP printers खोजता है; उसमें USB host support नहीं है। USB M1005 के लिए app का अपना print service ही सही तरीका है — इसलिए printer **FZ Print** service के अंदर जुड़ता है, built-in service के अंदर नहीं।

### Wi-Fi और नेटवर्क प्रिंटिंग

- **AirPrint/IPP**: PDF भेजा जाता है; copies, page-ranges, media, sides, colour, orientation, print-quality, media-type और print-scaling IPP attributes के रूप में जाते हैं। Custom paper के लिए `media-col` collection भेजा जाता है।
- **IPP authentication**: username/password देने पर HTTP Basic auth भेजा जाता है।
- **IPPS**: पहले HTTPS पर कोशिश; कनेक्शन न मिले तो उसी प्रिंटर पर सादे HTTP पर fallback।
- **Raw 9100**: जो प्रिंटर IPP नहीं बोलते, उनके लिए PDF सीधे socket पर भेजा जाता है। प्रिंटर को PDF समझना आना चाहिए।
- **LPD/LPR (port 515)**: RFC 1179 control + data files भेजे जाते हैं। Queue को PDF समझना आना चाहिए।
- **Windows/SMB**: jcifs-ng से SMB1–SMB3 share पर PDF लिखा जाता है। यह experimental है; printer share की जगह ऐसा share/folder दें जो आने वाली PDF को प्रिंट करता हो।
- **मैन्युअल IP**: पहले IPP पथों (`/ipp/print`, `/`, `/printers`) पर जाँच होती है; न मिले तो port 9100 direct printer जोड़ने का विकल्प मिलता है।
- **Bluetooth SPP**: paired printer चुनें या MAC address डालें। PDF सीधे SPP socket पर भेजा जाता है; vendor-specific format वाले प्रिंटर PDF नहीं समझेंगे।

### USB M1005

- VID `0x03f0`, PID `0x3b17`; printer-class bulk OUT endpoint; 16 KB chunks.
- PDF पहले 600 dpi 1-bit PBM में बदलता है, फिर vendored `foo2xqx` + JBIG-KIT encoder से XQX/JBIG बनता है।
- **Halftoning**: photo/image वाले पेज error diffusion (Floyd–Steinberg) से बनते हैं, जिससे gradients और चेहरे smooth रहते हैं। सिर्फ़ text वाले पेज crisp threshold रखते हैं। यह PC driver जैसा व्यवहार है; पहले हर PDF पर fixed threshold लगता था जिससे ID photo काली हो जाती थी।
- A4, Letter, A5; M1005 पर 4×6 पेपर सपोर्टेड नहीं है।
- M1005 monochrome है, इसलिए USB पर Color हमेशा Grayscale और Double-sided हमेशा Off रहता है।
- USB encoder केवल **arm64** के लिए prebuilt है; ऐप दूसरे ABI पर खुल सकता है, पर M1005 USB प्रिंटिंग arm64 पर ही चलेगी।

## फ़ीचर

- **फ़ाइलें**: PDF (password-protected सहित), JPG, PNG, WebP, BMP, GIF, HEIC/HEIF (Android 9+), TXT, CSV, HTML, Markdown, JSON, XML, LOG, DOCX, XLS, XLSX, PPTX, ODT और EML।
- **पेपर**: A4, Letter, Legal, A5, A6, B5, 4×6 और custom size (25–500 mm)।
- **लेआउट**: Copies 1–99, Pages (`1-3,5`), Reverse page order, Colour/Grayscale, Double-sided (long/short edge), Orientation, Quality, Media type, Scaling, Margins और Photo grid।
- **फ़ोटो**: एक साथ कई फ़ोटो, EXIF orientation, 1/2/4/6/9 प्रति पेज, fit/fill।
- **Office**: DOCX/XLS/XLSX/PPTX/ODT से टेक्स्ट निकालकर PDF बनाया जाता है (formatting, images और charts नहीं)।
- **WhatsApp/फ़ाइल मैनेजर**: generic MIME या बिना extension वाली फ़ाइल भी file content देखकर पहचानी जाती है; Excel के लिए पुराना `.xls` और नया `.xlsx` दोनों चलते हैं।
- **Open with**: PDF/Office/टेक्स्ट फ़ाइल पर "Open with → FZ Print" चुनकर सीधे प्रिंट स्क्रीन खोल सकते हैं (`ACTION_VIEW`)।
- **Recent** सूची (आखिरी 6 single-file picks; long-press से हटाएँ)।
- **प्रिंटर प्रबंधन**: auto-discovery, manual add, saved printers, long-press से status/remove।
- **प्रीव्यू**: चुने हुए पेपर के अनुपात में पेज, पेज बदलने के बटन, कुल पेज संख्या और tap-to-zoom full-screen viewer (pinch/drag/double-tap)।

## तकनीकी विवरण

- `minSdk 24`, `targetSdk 34`, `compileSdk 36`; package `com.fz.print`.
- Wi-Fi discovery: Android `NsdManager` से `_ipp._tcp`, `_ipps._tcp`, `_pdl-datastream._tcp` और `_printer._tcp`.
- IPP client: IPP/1.1 Print-Job और Get-Printer-Attributes; `HttpURLConnection`; Basic auth; IPPS से HTTP fallback.
- Raw client: port 9100, हर copy के लिए अलग socket.
- LPD client: RFC 1179, port 515, custom queue.
- Bluetooth client: SPP UUID `00001101-0000-1000-8000-00805F9B34FB`; secure socket fail होने पर insecure socket fallback.
- SMB client: `eu.agno3.jcifs:jcifs-ng`; SMB1 से SMB3 negotiation; optional domain\user authentication.
- PDF engine: `PdfRenderer` preview/raster के लिए; PDFBox-Android सिर्फ़ password हटाने और चुने हुए पेजों का subset बनाने के लिए।
- Web print: system `WebView` को printable width पर layout करके page-by-page capture; अधिकतम 30 पेज.
- USB raster: A4 `4960×7016`, Letter `5100×6600`, A5 `3500×4958`; 300 dpi से 600 dpi 1-bit PBM.
- Android PrintService: `FzPrintService` सिस्टम spooler से PDF लेता है, USB अनुमति माँगता है, और वही `M1005Printer.printPdf(...)` चलाता है। Page range सिस्टम spooler खुद PDF से हटा देता है; copies, paper size और orientation service लागू करती है। Printer discovery USB को हर 2 सेकंड जाँचती है; अनुमति या केबल बदलने पर destination का status अपडेट होता है। एक साथ in-app और system print होने पर USB जॉब्स एक-एक करके चलती हैं।
- Encoder: `app/src/main/jniLibs/arm64-v8a/libxqx.so` (prebuilt); स्रोत `app/src/main/cpp/xqx/`.
- Recent: केवल URI, नाम, type और समय `SharedPreferences` में; फ़ाइल कॉपी नहीं होती.
- NokoPrint का कोई proprietary code, asset, font या pack इस ऐप में नहीं है; सिर्फ़ UI/flow के लिए सामान्य design reference.

## बिल्ड

### GitHub Actions

`.github/workflows/android-build.yml` हर push पर debug APK बनाता है और `FZ-Print-debug` artifact में अपलोड करता है। हर build में `versionCode`/`versionName` `GITHUB_RUN_NUMBER` से बढ़ते हैं।

Debug APK अब repo की fixed key `keystore/fz-debug.jks` से sign होता है, इसलिए GitHub Actions और COTG दोनों की builds एक-दूसरे के ऊपर install हो जाती हैं। पहली बार पुरानी अलग-key वाली APK को uninstall करना पड़ेगा; उसके बाद बार-बार uninstall की ज़रूरत नहीं। यह सिर्फ़ debug key है (public repo में है), production release के लिए अलग private key इस्तेमाल करें।

### स्थानीय Gradle

```bash
sh gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

मुख्य dependencies:

```kotlin
implementation("com.tom-roush:pdfbox-android:2.0.27.0")
implementation("eu.agno3.jcifs:jcifs-ng:2.1.10") {
    exclude(group = "org.bouncycastle")
}
implementation("org.slf4j:slf4j-nop:1.7.36")
```

### Code On The Go (Android पर)

1. `CodeOnTheGoProjects/FZ-PRINT` फ़ोल्डर खोलें।
2. Gradle sync चलाएँ।
3. `assembleDebug` चलाएँ।
4. APK ऊपर बताई जगह मिलेगा।

XQX encoder पहले से arm64 के लिए build करके `app/src/main/jniLibs/arm64-v8a/libxqx.so` में रखा गया है। स्रोत बदलने पर Termux में:

```bash
sh tools/build-xqx.sh
```

## USB स्थिति जाँचें

- ऐप खुला हो तो प्रिंटर केबल लगाते ही वह USB डिवाइस को खुद खोजता है और ज़रूरत होने पर अनुमति माँगता है। होम स्क्रीन का नीला बार `USB · Connected`, `USB · Permission needed` या `USB · Not connected` दिखाता है।
- केबल लगाने पर मुख्य स्क्रीन अपने आप नहीं खुलती; एक छोटी अदृश्य activity सिर्फ़ USB अनुमति लेती है और बंद हो जाती है। अगर सिस्टम अनुमति डायलॉग दिखे तो **Allow** करें। इससे बार-बार app launch/crash की समस्या नहीं होती और USB auto-permission भी बनी रहती है।
- अगर स्थिति न बदले, तो होम स्क्रीन के `⋮` मेन्यू से **USB printer** खोलें। वहाँ फ़ोन को दिख रहे हर USB डिवाइस का VID/PID और interface दिखता है।
- उसी स्क्रीन में **USB diagnostics** log है। **Copy log** दबाकर log कॉपी करें और भेजें; इससे पता चलता है कि डिवाइस मिला या नहीं, अनुमति मिली या नहीं, और प्रिंट जॉब कहाँ रुका। अगर ऐप crash हुआ हो तो उसका पूरा stack trace भी log के नीचे `--- CRASH ---` के रूप में दिखता है।
- फ़ोन की Settings में OTG विकल्प हो तो उसे चालू करें। सिर्फ़ चार्जिंग वाला USB cable काम नहीं करेगा; प्रिंटर का data cable इस्तेमाल करें।
- होम स्क्रीन के नीचे `v1.0.x` दिखता है, जिससे पता चलता है कि नया build चल रहा है या पुराना।

## सीमाएँ

- सीधा USB मोड सिर्फ़ HP LaserJet M1005 (VID `0x03f0`, PID `0x3b17`) के लिए है; दूसरे XQX मॉडलों के PID जोड़ने होंगे।
- M1005 USB encoder arm64-only है।
- Raw/LPD/Bluetooth/SMB को PDF भेजा जाता है; उन पर paper size, colour, duplex और scaling का असर प्रिंटर/driver पर निर्भर है। PDF को दोबारा rasterize नहीं किया जाता।
- SMB printing experimental है। Windows shared printer को सीधे file-write से प्रिंट करना हमेशा संभव नहीं; hot-folder share ज़्यादा भरोसेमंद है।
- Bluetooth printer को PDF over SPP समझना आना चाहिए; कई सस्ते thermal printers सिर्फ़ ESC/POS या vendor format लेते हैं।
- IPPS में self-signed certificate वाले प्रिंटर HTTPS पर connect नहीं हो सकते; तब HTTP fallback की कोशिश होती है।
- IPP authentication सिर्फ़ HTTP Basic है; Digest/NTLM नहीं।
- Web print screenshot-based PDF बनाता है, इसलिए quality स्क्रीन width (~130 dpi A4) तक सीमित है; बहुत लंबे पेज पहले 30 पेज तक।
- DOCX/XLS/XLSX/PPTX/ODT में सिर्फ़ टेक्स्ट निकाला जाता है; images, table styling और fonts वैसे नहीं रहते। XLS में dates अंकों के रूप में दिख सकती हैं।
- HEIC/HEIF decoding Android 9 (API 28) या नए डिवाइस पर ही उपलब्ध है।
- M1005 पर 4×6 पेपर सपोर्टेड नहीं है।

## संरचना

```
app/src/main/java/com/fz/print/
   MainActivity.java          NokoPrint-style होम: printer bar, Documents/Photos/Web/Clipboard, Recent
   DevicesActivity.java       discovery, manual IPP/raw/LPD/SMB/BT add, status, saved/USB picker
   PrintActivity.java         प्रीव्यू + print settings + save-as-PDF + transport dispatch
   PrintServiceSettingsActivity.java  Android Printing settings + USB status
   WebPrintActivity.java      Web page को locally PDF में बदलना
   BaseActivity.java          साझा USB अनुमति, progress, alerts, header
   Ui.java                    प्रोग्रामेटिक UI helpers/colors
   printservice/
     FzPrintService.java      Android PrintService plugin (spooler PDF → M1005)
     FzDiscoverySession.java  System Print dialog में M1005 destination
     FzPrintJobRunner.java    PDF copy, USB permission, job progress/fail
     UsbPermissionRequester.java  Service context से bounded USB permission
   core/
     Printer.java             USB/IPP/raw/LPD/SMB/Bluetooth printer model
     PrinterStore.java        saved + selected printer
     PrinterDiscovery.java    NSD/mDNS discovery
     IppClient.java           IPP/AirPrint client, status/ink, Basic auth
     RawPrintClient.java      port 9100 client
     LpdPrintClient.java      RFC 1179 LPD client
     BluetoothPrintClient.java SPP client
     SmbPrintClient.java      jcifs-ng SMB client
     PdfTools.java            PDF password unlock + page subset
     PrintSettings.java       copies/pages/paper/color/duplex/orientation/layout
     PageRanges.java          page-range parse/validate/select
     RecentStore.java         recent files
     DocumentPrep.java        किसी भी input को PDF में बदलना
     PageSpec.java            पेपर साइज़ (standard + custom)
     PhotoPdfBuilder.java     फ़ोटो से PDF (grid layout)
     TextPdfBuilder.java      टेक्स्ट/HTML/DOCX/XLS/XLSX/PPTX/ODT से PDF
     XlsReader.java           legacy .xls (BIFF5/BIFF8) टेक्स्ट रीडर
     M1005Printer.java        PDF → PBM → XQX → USB orchestration
     PdfRaster.java           600 dpi 1-bit PBM और preview bitmaps
     XqxEncoder.java          libxqx.so encoder चलाना
     M1005Usb.java            M1005 USB discovery और bulk write
app/src/main/cpp/xqx/         vendored foo2xqx + JBIG-KIT GPL sources
app/src/main/jniLibs/arm64-v8a/libxqx.so  prebuilt encoder executable
tools/build-xqx.sh            encoder rebuild script
```

## लाइसेंस

`foo2xqx` GPL-2.0-or-later है। ऐप GPL-2.0-or-later के तहत वितरित करें; `LICENSE-GPL-2.0.txt` और `app/src/main/cpp/xqx/COPYING` देखें।

तीसरी लाइब्रेरी: PDFBox-Android (Apache 2.0), BouncyCastle (MIT-style), jcifs-ng (LGPL-2.1) और SLF4J (MIT)।
