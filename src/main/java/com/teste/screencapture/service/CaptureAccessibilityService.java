package com.teste.screencapture.service;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * O Android exige que um AccessibilityService esteja registrado e ativo para conceder
 * permissão de captura de tela via MediaProjection. O serviço não precisa processar
 * eventos — sua presença no sistema é o que importa.
 */
public class CaptureAccessibilityService extends AccessibilityService {

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {}

    @Override
    public void onInterrupt() {}
}
