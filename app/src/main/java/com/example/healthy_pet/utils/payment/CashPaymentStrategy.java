package com.example.healthy_pet.utils.payment;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.example.healthy_pet.R;
import com.example.healthy_pet.models.MedicalHistory;
import com.example.healthy_pet.utils.CurrencyUtils;

/**
 * [Concrete Strategy 2] Chiến lược thanh toán bằng Tiền mặt trực tiếp tại quầy thu ngân.
 * Giao diện preview tự mô phỏng đồng bộ chuẩn Google Stitch Light/Dark.
 */
public class CashPaymentStrategy implements PaymentStrategy {

    @Override
    public String getMethodCode() {
        return "CASH";
    }

    @Override
    public String getDisplayName() {
        return "Tiền mặt trực tiếp tại quầy thu ngân (CASH)";
    }

    @Override
    public String buildPaymentInfoOrQrUrl(MedicalHistory medicalHistory) {
        if (medicalHistory == null) {
            return "Vui lòng thanh toán tiền mặt trực tiếp tại quầy lễ tân.";
        }
        return "Vui lòng đọc mã hóa đơn Bệnh án #" + medicalHistory.getId()
                + " và nộp " + CurrencyUtils.formatVND(medicalHistory.getCost())
                + " tiền mặt trực tiếp cho thu ngân tại phòng khám.";
    }

    @Override
    public View buildPreviewView(Fragment fragment, MedicalHistory medicalHistory) {
        Context context = fragment.requireContext();
        String previewInfo = buildPaymentInfoOrQrUrl(medicalHistory);
        String amountFormatted = CurrencyUtils.formatVND(medicalHistory.getCost());
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(18 * density);

        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(pad, Math.round(12 * density), pad, Math.round(8 * density));

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Math.round(16 * density), Math.round(14 * density),
                Math.round(16 * density), Math.round(14 * density));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ContextCompat.getColor(context, R.color.stitch_surface_low));
        bg.setCornerRadius(14 * density);
        bg.setStroke(Math.max(1, Math.round(density)),
                ContextCompat.getColor(context, R.color.stitch_outline_variant));
        card.setBackground(bg);

        TextView tvAmount = new TextView(context);
        tvAmount.setText("Số tiền cần nộp: " + amountFormatted);
        tvAmount.setTextSize(15.5f);
        tvAmount.setTypeface(Typeface.DEFAULT_BOLD);
        tvAmount.setTextColor(ContextCompat.getColor(context, R.color.stitch_primary));
        card.addView(tvAmount);

        TextView tvCode = new TextView(context);
        tvCode.setText("Mã hóa đơn: #HPET" + medicalHistory.getId());
        tvCode.setTextSize(12.5f);
        tvCode.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tvCode.setTextColor(ContextCompat.getColor(context, R.color.stitch_on_surface));
        tvCode.setPadding(0, Math.round(4 * density), 0, Math.round(8 * density));
        card.addView(tvCode);

        TextView tvCashGuide = new TextView(context);
        tvCashGuide.setText(previewInfo);
        tvCashGuide.setTextSize(13.5f);
        tvCashGuide.setLineSpacing(2 * density, 1f);
        tvCashGuide.setTextColor(ContextCompat.getColor(context, R.color.stitch_on_surface_variant));
        card.addView(tvCashGuide);

        outer.addView(card);
        return outer;
    }

    @Override
    public String executePayment(Context context, MedicalHistory medicalHistory) {
        if (medicalHistory != null) {
            medicalHistory.setPaymentStatus("PAID");
            medicalHistory.setPaymentMethod(getMethodCode());
            return "Đã xác nhận thu thành công " + CurrencyUtils.formatVND(medicalHistory.getCost()) + " tiền mặt tại quầy!";
        }
        return "Đã hoàn thành thanh toán tiền mặt!";
    }
}
