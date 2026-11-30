package com.fz.print;

import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public final class MainActivity extends BaseActivity {

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        LinearLayout body = Ui.vertical(this);
        LinearLayout card = Ui.card(this);
        card.addView(Ui.title(this, "FZ Print - M1005"));
        TextView info = Ui.body(this,
                "फ़ोटो, PDF, Word और टेक्स्ट - सब एक ही जगह। फ़ाइल चुनें या किसी ऐप से शेयर करें; "
                        + "प्रीव्यू देखकर गहरा अंधेरा चुनें और HP LaserJet M1005 पर सीधे प्रिंट करें।");
        info.setPadding(0, dp(6), 0, dp(12));
        card.addView(info);
        Button open = Ui.button(this, "फ़ाइल चुनें और प्रीव्यू करें", true);
        open.setOnClickListener(view -> push(M1005Activity.class));
        card.addView(open);
        Ui.addWithMargin(body, card, 0);

        buildScreen("FZ Print", "एक कॉलम - फ़ोटो, PDF, Word, टेक्स्ट", false, body);
    }
}
