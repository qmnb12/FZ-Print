package com.fz.print;

import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fz.print.core.UsbSupport;

public final class MainActivity extends BaseActivity {

    private TextView usbStatus;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);
        body.addView(printerCard());
        Ui.gap(body, 12);
        Ui.addWithMargin(body, m1005Card(), 12);
        Ui.addWithMargin(body, featureCard(
                "फ़ोटो प्रिंट",
                "गैलरी से एक या कई फ़ोटो चुनें। एक पेज पर 1, 2 या 4 फ़ोटो लगाएँ, पेपर और ओरिएंटेशन चुनें।",
                "फ़ोटो चुनें", PhotoPrintActivity.class), 12);
        Ui.addWithMargin(body, featureCard(
                "PDF प्रिंट",
                "PDF को बिना बदले सीधे प्रिंटर पर भेजें। सभी पेज और पेज साइज़ सपोर्ट हैं।",
                "PDF चुनें", PdfPrintActivity.class), 12);
        Ui.addWithMargin(body, featureCard(
                "दस्तावेज़ और टेक्स्ट",
                "TXT, CSV, HTML, JSON, XML, LOG जैसी टेक्स्ट फ़ाइलें सीधे प्रिंट करें। दूसरी फ़ाइलों के लिए शेयर विकल्प मिलेगा।",
                "फ़ाइल चुनें", TextPrintActivity.class), 12);

        LinearLayout note = Ui.card(this);
        note.addView(Ui.title(this, "प्रिंट कैसे चलता है?"));
        TextView text = Ui.body(this,
                "सामान्य प्रिंटर Android प्रिंट डायलॉग से काम करते हैं। HP LaserJet M1005 host-based "
                        + "है, इसलिए उसके लिए अलग सीधा XQX USB मोड दिया गया है। दोनों मोड के लिए "
                        + "फ़ोन में OTG सपोर्ट ज़रूरी है।");
        text.setPadding(0, dp(6), 0, 0);
        note.addView(text);
        Ui.addWithMargin(body, note, 0);

        buildScreen("FZ Print", "USB प्रिंटर से फ़ोटो और दस्तावेज़ प्रिंट करें", false, body);
    }

    private LinearLayout printerCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "प्रिंटर"));
        TextView intro = Ui.body(this,
                "यह ऐप Android की प्रिंट सेवा से प्रिंट करता है, इसलिए HP, Canon, Epson, "
                        + "Brother और Mopria के समर्थित प्रिंटर काम करते हैं।");
        intro.setPadding(0, dp(6), 0, dp(8));
        card.addView(intro);

        usbStatus = Ui.body(this, "");
        usbStatus.setTextColor(Ui.PRIMARY);
        usbStatus.setPadding(0, 0, 0, dp(10));
        card.addView(usbStatus);

        LinearLayout buttons = Ui.row(this);
        Button setup = Ui.button(this, "प्रिंटर सेटअप", true);
        LinearLayout.LayoutParams setupParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        setupParams.rightMargin = dp(8);
        buttons.addView(setup, setupParams);
        Button settings = Ui.button(this, "प्रिंट सेटिंग्स", false);
        buttons.addView(settings, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        setup.setOnClickListener(view -> push(PrinterHelpActivity.class));
        settings.setOnClickListener(view -> openPrintSettings());
        card.addView(buttons);
        return card;
    }

    private LinearLayout m1005Card() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "HP LaserJet M1005 - सीधा USB"));
        TextView body = Ui.body(this,
                "NokoPrint जैसा सीधा मोड: PDF को XQX/JBIG में बदलकर OTG USB पर भेजता है। "
                        + "टेस्ट पेज, USB अनुमति और 600 dpi मोनोक्रोम प्रिंटिंग शामिल है।");
        body.setPadding(0, dp(6), 0, dp(12));
        card.addView(body);
        Button button = Ui.button(this, "M1005 USB खोलें", true);
        button.setOnClickListener(view -> push(M1005Activity.class));
        card.addView(button);
        return card;
    }

    private LinearLayout featureCard(String title, String description,
                                     String action, Class<?> target) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, title));
        TextView body = Ui.body(this, description);
        body.setPadding(0, dp(6), 0, dp(12));
        card.addView(body);
        Button button = Ui.button(this, action, false);
        button.setOnClickListener(view -> push(target));
        card.addView(button);
        return card;
    }

    private void openPrintSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_PRINT_SETTINGS));
        } catch (Exception error) {
            alert("प्रिंट सेटिंग्स", "इस डिवाइस पर प्रिंट सेटिंग्स नहीं खुल सकीं।");
        }
    }

    private void refreshUsb() {
        if (usbStatus == null) return;
        UsbSupport.Scan scan = UsbSupport.scan(this);
        usbStatus.setText(UsbSupport.summary(scan));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshUsb();
    }
}
