package com.teste.screencapture.util;

import android.content.Context;
import android.provider.Settings;
import android.text.TextUtils;
import com.teste.screencapture.service.CaptureAccessibilityService;

public final class AccessibilityUtil {

    private AccessibilityUtil() {}

    public static boolean isEnabled(Context context) {
        String services = Settings.Secure.getString(
                context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        );

        if (services == null || services.isEmpty()) return false;

        // O sistema armazena os serviços ativos separados por ':' no formato "pacote/classeCompleta"
        // getEnabledAccessibilityServiceList() pode omitir serviços dependendo do feedback type declarado;
        // ler Settings.Secure diretamente é o único método realmente confiável
        String target = context.getPackageName() + "/" + CaptureAccessibilityService.class.getName();

        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(services);
        while (splitter.hasNext()) {
            if (splitter.next().equalsIgnoreCase(target)) return true;
        }
        return false;
    }
}
