# FZ Print

USB प्रिंटर से फ़ोटो, PDF और टेक्स्ट फ़ाइलें प्रिंट करने वाला हल्का Android ऐप।

## मुख्य बात

ऐप के दो प्रिंट मोड हैं:

1. **सामान्य मोड** — Android की प्रिंट सेवा (`PrintManager` + `PrintDocumentAdapter`)। HP (OTG-सपोर्टेड/PCL मॉडल), Canon, Epson, Brother, Samsung और Mopria प्रिंटर इससे काम करते हैं।
2. **M1005 सीधा USB मोड** — PDF को 600 dpi मोनोक्रोम PBM में रेंडर करके `foo2xqx` से XQX/JBIG डेटा बनाता है और USB OTG पर सीधे भेजता है।

**ज़रूरी:** HP LaserJet M1005 **host-based** प्रिंटर है। HP की सूची के अनुसार M1005 USB OTG + HP Print Service Plugin से सपोर्टेड नहीं है, इसलिए यह Android प्रिंट डायलॉग में नहीं आएगा। इस ऐप का अलग सीधा XQX मोड इसी मॉडल के लिए है।

## फ़ीचर

- गैलरी से एक साथ कई फ़ोटो चुनें
- एक पेज पर 1, 2 या 4 फ़ोटो
- A4, Letter, 4x6 और A5 पेपर, पोर्ट्रेट/लैंडस्केप
- फ़ोटो को पूरा फ़िट करें या किनारे तक भरें
- PDF को बिना बदले सीधे प्रिंट करें
- TXT, CSV, HTML, JSON, XML, LOG, MD जैसी टेक्स्ट फ़ाइलें प्रिंट करें
- एकल छवि (JPG, PNG, WebP, BMP, GIF) प्रिंट करें
- Word/Excel/PowerPoint जैसी फ़ाइलों के लिए दूसरे ऐप में खोलने या शेयर करने का विकल्प
- HP LaserJet M1005 के लिए NokoPrint जैसा सीधा USB XQX मोड
- एक टाप में फ़ोटो/PDF/टेक्स्ट चुनकर सीधे M1005 पर प्रिंट
- किसी भी ऐप से फ़ोटो/PDF/टेक्स्ट को **FZ Print** में शेयर करके M1005 पर प्रिंट
- M1005 USB अनुमति, कनेक्शन जाँच और टेस्ट पेज
- USB डिवाइस और प्रिंटर इंटरफ़ेस की जाँच
- HP Print Service Plugin इंस्टॉल/खोलने का शॉर्टकट
- Android 7.0 (API 24) और ऊपर

## M1005 सीधा USB मोड

होम स्क्रीन से **M1005 सीधा USB** खोलें:

1. OTG केबल से M1005 जोड़ें और प्रिंटर चालू करें।
2. होम स्क्रीन पर **फ़ाइल चुनें और प्रिंट करें** दबाएँ। पहली बार USB अनुमति स्वीकार करें।
3. फ़ोटो, PDF या टेक्स्ट फ़ाइल चुनें; ऐप खुद उसे 600 dpi मोनोक्रोम XQX में बदलकर भेज देगा।
4. दूसरे ऐप से फ़ाइल शेयर करते समय शेयर शीट में **FZ Print** चुनें; प्रिंट अपने आप शुरू हो जाएगा।
5. जाँच के लिए M1005 स्क्रीन में **टेस्ट पेज भेजें** दबाएँ।

तकनीकी विवरण:

- उपकरण: USB VID `0x03f0`, PID `0x3b17`; printer class interface; bulk OUT endpoint `0x02`; 16 KB chunks.
- रास्टर: A4 `4960x7016`, Letter `5100x6600`, A5 `3500x4958`; 300 dpi से 600 dpi 1-bit PBM; टेक्स्ट/PDF के लिए threshold, फ़ोटो के लिए 4x4 ordered dithering।
- encoder: vendored `foo2xqx` + JBIG-KIT, arm64 Android executable `app/src/main/jniLibs/arm64-v8a/libxqx.so` के रूप में पैक।
- पेपर: A4, Letter, A5। 4x6 M1005 पर सपोर्टेड नहीं है।
- लाइसेंस: `foo2xqx` GPL-2.0-or-later है। इस मोड को शामिल ऐप को GPL-2.0-or-later के तहत वितरित करें; `LICENSE-GPL-2.0.txt` और `app/src/main/cpp/xqx/COPYING` देखें।
- हर GitHub बिल्ड में `versionCode`/`versionName` `GITHUB_RUN_NUMBER` से बढ़ते हैं; COTG/local बिल्ड के लिए कोड में fallback version रखा गया है।

बाहर से काम कराने के विकल्प अभी भी हैं: PrintHand, Print Bridge: USB Printer, NokoPrint, या CUPS/Raspberry Pi पर `foo2xqx`/HPLIP + IPP।

## दूसरे USB प्रिंटर

HP Print Service Plugin USB OTG पर सिर्फ़ PCL3/PCL5 प्रिंटर के साथ काम करता है। Modern PCL printers (जैसे LaserJet Pro) चलेंगे; host-based models (M1005, 1020, P1005, P1006 आदि) नहीं चलेंगे। Canon/Epson/Brother/Samsung के लिए उनकी print service और model की compatibility देखें।

## बिल्ड

### Code On The Go (Android पर)

1. `CodeOnTheGoProjects/FZ-PRINT` फ़ोल्डर खोलें।
2. Gradle sync चलाएँ।
3. `assembleDebug` चलाएँ।
4. APK यहाँ मिलेगा: `app/build/outputs/apk/debug/app-debug.apk`

XQX encoder पहले से arm64 के लिए build करके `app/src/main/jniLibs/arm64-v8a/libxqx.so` में रखा गया है। स्रोत बदलने पर Termux में चलाएँ:

```bash
sh tools/build-xqx.sh
```

यह स्क्रिप्ट `app/src/main/cpp/xqx/` के C स्रोत से नया executable बनाती है। दूसरी ABIs के लिए अभी अलग binary जोड़नी होगी।

### GitHub Actions

`.github/workflows/android-build.yml` हर push पर debug APK बनाता है और artifact में अपलोड करता है। पहली बार repo push करते समय:

```bash
cd FZ-PRINT
git init
git add .
git commit -m "FZ Print: Android USB printing app"
git branch -M main
git remote add origin https://github.com/<user>/<repo>.git
git push -u origin main
```

### स्थानीय Gradle

```bash
./gradlew :app:assembleDebug
```

## सीमाएँ

- सामान्य मोड ESC/POS, PCL आदि कच्चे USB कमांड नहीं भेजता; वह Android प्रिंट सेवा पर निर्भर है।
- M1005 सीधा मोड सिर्फ़ HP LaserJet M1005 (VID `0x03f0`, PID `0x3b17`) के लिए है; दूसरे XQX मॉडलों के PID जोड़ने होंगे।
- M1005 सीधा मोड arm64 Android पर ही काम करता है, क्योंकि encoder arm64 executable है।
- M1005 पर 4x6 पेपर सपोर्टेड नहीं है।
- Word, Excel और PowerPoint फ़ाइलों को पहले किसी दस्तावेज़ ऐप (जैसे FZ Office) में खोलकर वहाँ से प्रिंट करना होगा।
- सामान्य मोड के प्रिंटर के लिए उसकी print service इंस्टॉल होनी चाहिए।

## संरचना

```
app/src/main/java/com/fz/print/
   MainActivity.java          होम स्क्रीन
   M1005Activity.java         M1005 USB अनुमति, सेटिंग्स, टेस्ट पेज
   PhotoPrintActivity.java    फ़ोटो चुनना, लेआउट, PDF बनाना
   PdfPrintActivity.java      मूल PDF प्रिंट
   TextPrintActivity.java     टेक्स्ट/दूसरी फ़ाइलें
   PrinterHelpActivity.java   USB और प्रिंट सेवा सेटअप
   BaseActivity.java          साझा हेडर, USB अनुमति, M1005 जॉब, प्रोग्रेस, अलर्ट
   Ui.java                    प्रोग्रामेटिक UI हेल्पर
   core/
     PageSpec.java            पेपर साइज़ और ओरिएंटेशन
     PhotoPdfBuilder.java     फ़ोटो से प्रिंट-योग्य PDF
     TextPdfBuilder.java      टेक्स्ट/HTML से PDF
     PdfPrintAdapter.java     PDF को Android प्रिंट स्पूलर तक भेजना
     PrintSupport.java        PrintManager कॉल
     PdfPages.java            PDF पेज गिनती
     UsbSupport.java          USB डिवाइस जाँच
     M1005Printer.java        PDF → PBM → XQX → USB ऑर्केस्ट्रेशन
     PdfRaster.java           PdfRenderer से 600 dpi 1-bit PBM
     XqxEncoder.java          libxqx.so encoder चलाना
     M1005Usb.java            M1005 USB discovery और bulk write
 app/src/main/cpp/xqx/        vendored foo2xqx + JBIG-KIT GPL sources
 app/src/main/jniLibs/arm64-v8a/libxqx.so .prebuilt encoder executable
 tools/build-xqx.sh           encoder rebuild script
```
