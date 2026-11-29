package com.techno.settings;

import android.content.Context;
import android.view.LayoutInflater;
import android.widget.Button;

/** Port of AOSP WifiConfigUiBase. */
interface WifiConfigUi {
    Context getContext();
    WifiConfigController getController();
    LayoutInflater getLayoutInflater();
    boolean isEdit();
    void setTitle(int id);
    void setTitle(CharSequence title);
    void setSubmitButton(CharSequence text);
    void setForgetButton(CharSequence text);
    void setCancelButton(CharSequence text);
    Button getSubmitButton();
    Button getForgetButton();
    Button getCancelButton();
}
