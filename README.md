# FZ Print

HP LaserJet M1005 के लिए आसान Android USB प्रिंट ऐप। फ़ोटो, PDF, Word (docx) और टेक्स्ट एक ही जगह से चुनें, प्रीव्यू देखें, अंधेरा तय करें और OTG USB पर सीधे प्रिंट करें।

## मुख्य बात

- सिर्फ़ एक कॉलम: फ़ाइल चुनें या किसी ऐप से **FZ Print** में शेयर करें।
- प्रिंट से पहले मोनोक्रोम **प्रीव्यू** दिखता है; "प्रिंट करें" दबाने पर ही जॉब भेजी जाती है।
- **कितना गहरा** विकल्प (0–100%, डिफ़ॉल्ट 50%) प्रीव्यू और दोनों में ही लागू होता है।
- HP Print Service Plugin या NokoPrint की ज़रूरत नहीं; M1005 के लिए XQX/JBIG डेटा ऐप खुद बनाता है।

## इस्तेमाल

1. OTG केबल से HP LaserJet M1005 जोड़ें और प्रिंटर चालू करें।
2. होम स्क्रीन पर **फ़ाइल चुनें और प्रीव्यू करें** दबाएँ; या किसी ऐप से फ़ाइल शेयर करें।
3. फ़ोटो, PDF, docx या टेक्स्ट फ़ाइल चुनें। कई फ़ोटो एक-प्रति-पेज जुड़ जाती हैं।
4. पेपर, कॉपियाँ, रेंडरिंग और गहरा अंधेरा चुनें।
5. प्रीव्यू में "प्रिंट करें" दबाएँ। पहली बार Android USB अनुमति स्वीकार करें।

## फ़ीचर

- JPG, PNG, WebP, BMP, GIF फ़ोटो
- PDF, TXT, CSV, HTML, JSON, XML, LOG, MD, DOCX
- A4, Letter, A5; 1–3 कॉपियाँ
- 600 dpi मोनोक्रोम XQX/JBIG आउटपुट
- फ़ोटो के लिए 4x4 ordered dithering; टेक्स्ट/PDF के लिए threshold
- प्रीव्यू, गहरा अंधेरा नियंत्रण, USB स्थिति और अनुमति जाँच
- NokoPrint जैसी **USB Printers** स्क्रीन, कनेक्ट popup और हरा-भ्रा कनेक्शन indicator (ऐप खुला होने पर ही AUTO Detect)
- NokoPrint जैसे **Print Settings** और **Print Preview** सारांश (Copies, Pages, Singly, One side only, Scale to fit, Paper)
- **“केबल लगाते ही अपने आप कनेक्ट”** विकल्प; M1005 सेटिंग्स से चालू/बंद भी किया जा सकता है
- शेयर शीट से सीधा प्रिंट (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)

## तकनीकी विवरण

- उपकरण: USB VID `0x03f0`, PID `0x3b17`; printer class interface; bulk OUT endpoint `0x02`; 16 KB chunks.
- रास्टर: A4 `4960x7016`, Letter `5100x6600`, A5 `3500x4958`; 300 dpi से 600 dpi 1-bit PBM.
- गहरा अंधेरा: luminance को `50%` पर मानक रखा गया है; `100%` पर luminance 100 घटता है, `0%` पर 100 बढ़ता है।
- encoder: vendored `foo2xqx` + JBIG-KIT, arm64 Android executable `app/src/main/jniLibs/arm64-v8a/libxqx.so` के रूप में पैक।
- DOCX: `word/document.xml` से सादा टेक्स्ट निकाला जाता है; छवियाँ/जटिल लेआउट शामिल नहीं होते।
- USB attach: ऐप खुला होने पर ही dynamic receiver cable event पकड़ता है, USB Printers/मुख्य स्क्रीन refresh होती है और “केबल लगाते ही कनेक्ट” चालू होने पर अनुमति अपने आप चलती है; app band hone पर कोई system dialog नहीं।
- एक बार कनेक्ट होने के बाद flag सेव हो जाता है, इसलिए आगे चुपचाप कनेक्ट रहता है और बार-बार popup/alert नहीं दिखता; Android का system USB permission dialog सिस्टम-नियंत्रित है।
- लाइसेंस: `foo2xqx` GPL-2.0-or-later है। ऐप को GPL-2.0-or-later के तहत वितरित करें; `LICENSE-GPL-2.0.txt` और `app/src/main/cpp/xqx/COPYING` देखें।
- हर GitHub बिल्ड में `versionCode`/`versionName` `GITHUB_RUN_NUMBER` से बढ़ते हैं; COTG/local बिल्ड के लिए कोड में fallback version रखा गया है।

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

### GitHub Actions

`.github/workflows/android-build.yml` हर push पर debug APK बनाता है और `FZ-Print-debug` artifact में अपलोड करता है।

### स्थानीय Gradle

```bash
./gradlew :app:assembleDebug
```

## सीमाएँ

- सीधा मोड सिर्फ़ HP LaserJet M1005 (VID `0x03f0`, PID `0x3b17`) के लिए है; दूसरे XQX मॉडलों के PID जोड़ने होंगे।
- सीधा मोड arm64 Android पर ही काम करता है, क्योंकि encoder arm64 executable है।
- M1005 पर 4x6 पेपर सपोर्टेड नहीं है।
- DOCX में सिर्फ़ टेक्स्ट निकाला जाता है; छवियाँ, टेबल styling और फ़ॉन्ट वहीं के नहीं रहते।
- प्रीव्यू सिर्फ़ पहला पेज दिखाता है; कुल पेज संख्या कैप्शन में लिखी जाती है।

## संरचना

```
app/src/main/java/com/fz/print/
   MainActivity.java          एक-कॉलम होम स्क्रीन
   M1005Activity.java         फ़ाइल/शेयर, प्रीव्यू, गहरा अंधेरा, USB अनुमति, XQX जॉब
   BaseActivity.java          साझा हेडर, USB अनुमति, M1005 जॉब, प्रोग्रेस, अलर्ट
   Ui.java                    प्रोग्रामेटिक UI हेल्पर
   core/
     PageSpec.java            पेपर साइज़
     PhotoPdfBuilder.java     फ़ोटो से PDF
     TextPdfBuilder.java      टेक्स्ट/HTML/DOCX से PDF
     M1005Printer.java        PDF → PBM → XQX → USB ऑर्केस्ट्रेशन
     PdfRaster.java           600 dpi 1-bit PBM और प्रीव्यू bitmap
     XqxEncoder.java          libxqx.so encoder चलाना
     M1005Usb.java            M1005 USB discovery और bulk write
app/src/main/cpp/xqx/         vendored foo2xqx + JBIG-KIT GPL sources
app/src/main/jniLibs/arm64-v8a/libxqx.so  prebuilt encoder executable
tools/build-xqx.sh            encoder rebuild script
```
