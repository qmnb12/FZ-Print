# FZ Print

FZ Print एक सीधा Android प्रिंट ऐप है — NokoPrint जैसी सरल होम स्क्रीन, प्रिंटर चुनने की सुविधा, प्रीव्यू और प्रिंट सेटिंग्स। यह **Wi-Fi (AirPrint/IPP और raw 9100)** और **HP LaserJet M1005 OTG USB** दोनों पर प्रिंट करता है। कोई अकाउंट, क्लाउड या विज्ञापन नहीं; दस्तावेज़ डिवाइस पर ही रहते हैं।

## मुख्य बात

- NokoPrint जैसी होम स्क्रीन: **Documents**, **Photos and images**, **Web pages** और हाल में खोली गई फ़ाइलों की **Recent** सूची।
- ऊपर नीली **प्रिंटर बार**: चुना हुआ प्रिंटर, USB स्थिति और प्रिंटर बदलने का विकल्प।
- Wi-Fi प्रिंटर अपने आप खोजे जाते हैं (AirPrint/IPP, IPPS और raw 9100); चाहें तो IP/होस्टनाम से मैन्युअल भी जोड़ सकते हैं।
- प्रिंट से पहले **प्रीव्यू** और NokoPrint जैसी सेटिंग्स: Copies, Pages, Paper size, Color, Double-sided, Orientation; USB के लिए Darkness और Photo/Normal rendering।
- **Pages** अब USB M1005 पर भी काम करता है — जैसे `1-3,5` सिर्फ़ चुने हुए पेज प्रिंट करता है।
- **Web pages**: ऐप के अंदर पेज खुलता है और स्थानीय रूप से PDF बनाकर प्रिंट होता है; पेज किसी सर्वर पर नहीं भेजा जाता।
- किसी भी ऐप से **Share → FZ Print** करके सीधे प्रिंट स्क्रीन खोल सकते हैं।

## इस्तेमाल

1. ऊपर नीली प्रिंटर बार दबाएँ।
2. **Wi-Fi प्रिंटर** अपने आप दिखते हैं; न दिखे तो **Add printer by IP** से IP, पोर्ट (आम तौर पर 631) और IPP path डालें।
3. **HP LaserJet M1005** OTG केबल से जोड़ें और प्रिंटर चालू करें; पहली बार Android USB अनुमति दें।
4. होम से Documents, Photos या Web pages चुनें — या Recent से कोई फ़ाइल दोबारा खोलें।
5. प्रीव्यू में सेटिंग्स जाँचें और **Print** दबाएँ।

### Wi-Fi प्रिंटिंग

- **AirPrint/IPP**: प्रिंटर को PDF भेजा जाता है; copies, page-ranges, media, sides, colour और orientation IPP attributes के रूप में जाते हैं।
- **IPPS**: पहले HTTPS पर कोशिश; सर्टिफ़िकेट/कनेक्शन न मिले तो उसी प्रिंटर पर सादे HTTP पर fallback।
- **Raw 9100**: जो प्रिंटर IPP नहीं बोलते, उनके लिए PDF सीधे socket पर भेजा जाता है। प्रिंटर को PDF समझना आना चाहिए।
- **मैन्युअल IP**: पहले IPP पथों (`/ipp/print`, `/`, `/printers`) पर जाँच होती है; न मिले तो port 9100 direct printer जोड़ने का विकल्प मिलता है।

### USB M1005

- VID `0x03f0`, PID `0x3b17`; printer-class bulk OUT endpoint; 16 KB chunks.
- PDF पहले 600 dpi 1-bit PBM में बदलता है, फिर vendored `foo2xqx` + JBIG-KIT encoder से XQX/JBIG बनता है।
- A4, Letter, A5; M1005 पर 4×6 पेपर सपोर्टेड नहीं है।
- M1005 monochrome है, इसलिए USB पर Color हमेशा Grayscale और Double-sided हमेशा Off रहता है।
- USB encoder केवल **arm64** के लिए prebuilt है; ऐप दूसरे ABI पर खुल सकता है, पर M1005 USB प्रिंटिंग arm64 पर ही चलेगी।

## फ़ीचर

- JPG, PNG, WebP, BMP, GIF फ़ोटो
- PDF, TXT, CSV, HTML, JSON, XML, LOG, MD, DOCX
- A4, Letter, A5, 4×6 (4×6 सिर्फ़ Wi-Fi प्रिंटर के लिए)
- 1–10 कॉपियाँ
- Pages: `1-3,5` जैसी range — USB और IPP दोनों पर
- Colour/Grayscale, duplex (long/short edge), orientation — Wi-Fi प्रिंटर पर
- USB darkness (0–100%) और Photo/Normal rendering
- Recent सूची (आखिरी 6 single-file picks; long-press से हटाएँ)
- Wi-Fi प्रिंटर auto-discovery, manual IP, saved printers और selected printer
- Share sheet से सीधा प्रिंट (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
- प्रीव्यू में पेज बदलने के बटन और कुल पेज संख्या

## तकनीकी विवरण

- `minSdk 24`, `targetSdk 34`, `compileSdk 36`; package `com.fz.print`.
- Wi-Fi discovery: Android `NsdManager` से `_ipp._tcp`, `_ipps._tcp`, `_pdl-datastream._tcp`.
- IPP client: IPP/1.1 Print-Job और Get-Printer-Attributes; `HttpURLConnection`; IPPS से HTTP fallback.
- Raw client: port 9100, हर copy के लिए अलग socket.
- Web print: system `WebView` को printable width पर layout करके page-by-page capture; अधिकतम 30 पेज; फिर उसी PDF को सामान्य प्रिंट फ़्लो में भेजा जाता है।
- USB raster: A4 `4960×7016`, Letter `5100×6600`, A5 `3500×4958`; 300 dpi से 600 dpi 1-bit PBM.
- Encoder: `app/src/main/jniLibs/arm64-v8a/libxqx.so` (prebuilt); स्रोत `app/src/main/cpp/xqx/`.
- DOCX: `word/document.xml` से सादा टेक्स्ट; छवियाँ/जटिल layout शामिल नहीं.
- Recent: केवल URI, नाम, type और समय `SharedPreferences` में; फ़ाइल कॉपी नहीं होती.
- NokoPrint का कोई proprietary code, asset, font या pack इस ऐप में नहीं है; सिर्फ़ UI/flow के लिए सामान्य design reference.

## बिल्ड

### GitHub Actions

`.github/workflows/android-build.yml` हर push पर debug APK बनाता है और `FZ-Print-debug` artifact में अपलोड करता है। हर build में `versionCode`/`versionName` `GITHUB_RUN_NUMBER` से बढ़ते हैं।

### स्थानीय Gradle

```bash
./gradlew :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

### Code On The Go (Android पर)

1. `CodeOnTheGoProjects/FZ-PRINT` फ़ोल्डर खोलें।
2. Gradle sync चलाएँ।
3. `assembleDebug` चलाएँ।
4. APK ऊपर बताई जगह मिलेगा।

XQX encoder पहले से arm64 के लिए build करके `app/src/main/jniLibs/arm64-v8a/libxqx.so` में रखा गया है। स्रोत बदलने पर Termux में:

```bash
sh tools/build-xqx.sh
```

## सीमाएँ

- सीधा USB मोड सिर्फ़ HP LaserJet M1005 (VID `0x03f0`, PID `0x3b17`) के लिए है; दूसरे XQX मॉडलों के PID जोड़ने होंगे।
- M1005 USB encoder arm64-only है।
- Wi-Fi प्रिंटर को PDF समझना आना चाहिए (AirPrint प्रिंटर आम तौर पर समझते हैं); raw 9100 भी PDF ही भेजता है।
- IPP authentication (username/password) अभी नहीं है; खुले local-network प्रिंटर के लिए बना है।
- Web print पेज का screenshot-based PDF बनाता है, इसलिए quality स्क्रीन width (~130 dpi A4) तक सीमित है; बहुत लंबे पेज पहले 30 पेज तक.
- DOCX में सिर्फ़ टेक्स्ट निकाला जाता है; images, table styling और fonts वैसे नहीं रहते.
- M1005 पर 4×6 पेपर सपोर्टेड नहीं है.
- PDF passwords/encryption अभी सपोर्टेड नहीं; ऐसी PDF खोलने पर त्रुटि दिखेगी.

## संरचना

```
app/src/main/java/com/fz/print/
   MainActivity.java          NokoPrint-style होम: printer bar, Documents/Photos/Web, Recent
   DevicesActivity.java       Wi-Fi discovery, manual IP, saved/USB printer picker
   PrintActivity.java         प्रीव्यू + NokoPrint-style print settings + print flow
   WebPrintActivity.java      Web page को locally PDF में बदलना
   BaseActivity.java          साझा USB अनुमति, progress, alerts, header
   Ui.java                    प्रोग्रामेटिक UI helpers/colors
   core/
     Printer.java             USB/IPP/raw printer model
     PrinterStore.java        saved + selected printer
     PrinterDiscovery.java    NSD/mDNS discovery
     IppClient.java           IPP/AirPrint client
     RawPrintClient.java      port 9100 client
     PrintSettings.java       copies/pages/paper/color/duplex/orientation
     PageRanges.java          page-range parse/validate
     RecentStore.java         recent files
     DocumentPrep.java        किसी भी input को PDF में बदलना
     PageSpec.java            पेपर साइज़
     PhotoPdfBuilder.java     फ़ोटो से PDF
     TextPdfBuilder.java      टेक्स्ट/HTML/DOCX से PDF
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
