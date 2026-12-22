package com.ericksproductions.nexaremote;

import android.content.Context;
import android.view.KeyEvent;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.widget.EditText;

/**
 * Campo de captura del modo «Escribir en vivo».
 *
 * Empieza vacío de verdad (sin carácter centinela) para que el
 * corrector del teclado (Gboard) autocapitalice el inicio de frase,
 * sugiera y autocorrija con el contexto natural. El borrado con el
 * campo vacío no genera cambio de texto, así que se intercepta aquí
 * en el InputConnection y se avisa para enviar Backspace a la PC.
 */
public final class CampoCaptura extends EditText {
    public interface AlBorrarEnVacio {
        void borrar(int veces);
    }

    private AlBorrarEnVacio alBorrarEnVacio;

    public CampoCaptura(Context ctx) {
        super(ctx);
    }

    public void alBorrarEnVacio(AlBorrarEnVacio oyente) {
        alBorrarEnVacio = oyente;
    }

    @Override
    public InputConnection onCreateInputConnection(EditorInfo outAttrs) {
        InputConnection base = super.onCreateInputConnection(outAttrs);
        if (base == null) return null;
        return new InputConnectionWrapper(base, true) {
            @Override
            public boolean deleteSurroundingText(int beforeLength, int afterLength) {
                // Sin texto antes del cursor, el borrado no cambia el
                // campo: va directo a la PC como Backspace.
                if (beforeLength > 0 && getSelectionStart() <= 0
                        && getSelectionEnd() <= 0) {
                    if (alBorrarEnVacio != null) alBorrarEnVacio.borrar(beforeLength);
                    return true;
                }
                return super.deleteSurroundingText(beforeLength, afterLength);
            }

            @Override
            public boolean sendKeyEvent(KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && event.getKeyCode() == KeyEvent.KEYCODE_DEL
                        && getSelectionStart() <= 0 && getSelectionEnd() <= 0) {
                    if (alBorrarEnVacio != null) alBorrarEnVacio.borrar(1);
                    return true;
                }
                return super.sendKeyEvent(event);
            }
        };
    }
}
