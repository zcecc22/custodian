package xyz.frentzel.custodian.login;

import android.inputmethodservice.InputMethodService;

/**
 * A keyboard without keys. Google's keyboard shows the autofill suggestions itself, where a test can't
 * tap them. With this one, Android shows them in a list below the field.
 */
public class PlainKeyboard extends InputMethodService {
}
