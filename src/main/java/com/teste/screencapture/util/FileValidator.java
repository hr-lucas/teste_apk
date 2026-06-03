package com.teste.screencapture.util;

import java.io.File;

/**
 * Valida a integridade do arquivo gerado pela captura antes de reportar sucesso ao usuário.
 * Um arquivo vazio indica falha silenciosa no pipeline de compressão do Bitmap.
 */
public final class FileValidator {

    private FileValidator() {}

    public static boolean isValid(File file) {
        return file != null && file.exists() && file.length() > 0;
    }
}
