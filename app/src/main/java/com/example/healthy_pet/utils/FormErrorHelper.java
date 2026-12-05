package com.example.healthy_pet.utils;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import androidx.annotation.Nullable;
import com.google.android.material.textfield.TextInputLayout;

/**
 * Tiện ích chuẩn hóa hiển thị lỗi cho TextInputLayout theo phong cách Google Stitch:
 * - Đổi viền ô nhập thành màu đỏ (boxStrokeErrorColor)
 * - Hiển thị dòng chữ lỗi nhỏ màu đỏ phía dưới ô nhập (không tạo popup đen, không đẩy xô lệch UI)
 * - Tự động xóa trạng thái lỗi ngay khi người dùng bắt đầu nhập lại.
 */
public final class FormErrorHelper {

    private FormErrorHelper() {
    }

    public static void attachAutoClear(@Nullable TextInputLayout til, @Nullable EditText editText) {
        if (til == null || editText == null) return;
        til.setErrorIconDrawable(null);
        if (til.getHelperText() == null || til.getHelperText().length() == 0) {
            til.setHelperTextEnabled(true);
            til.setHelperText(" ");
        }
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (til.getError() != null) {
                    clearError(til);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    public static void showError(@Nullable TextInputLayout til,
                                 @Nullable EditText editText,
                                 @Nullable String message) {
        if (editText != null) {
            editText.setError(null);
        }
        if (til != null) {
            til.setErrorIconDrawable(null);
            til.setErrorEnabled(true);
            til.setError(message);
        }
        if (editText != null) {
            editText.requestFocus();
        }
    }

    public static void clearError(@Nullable TextInputLayout til) {
        if (til == null) return;
        til.setError(null);
        til.setHelperTextEnabled(true);
        til.setHelperText(" ");
    }

    public static void clearAll(@Nullable TextInputLayout... layouts) {
        if (layouts == null) return;
        for (TextInputLayout til : layouts) {
            clearError(til);
        }
    }
}
