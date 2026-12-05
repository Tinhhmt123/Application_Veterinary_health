package com.example.healthy_pet.utils.payment;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.bumptech.glide.Glide;
import com.example.healthy_pet.R;
import com.example.healthy_pet.models.MedicalHistory;
import com.example.healthy_pet.utils.CurrencyUtils;
import java.math.BigDecimal;

/**
 * [Concrete Strategy 1] Chiến lược thanh toán chuyển khoản Ngân hàng qua mã VietQR động.
 * Giao diện preview tự mô phỏng đồng bộ chuẩn Google Stitch Light/Dark.
 */
public class VietQrPaymentStrategy implements PaymentStrategy {

    private static final String BANK_ID = "VCB";
    private static final String ACCOUNT_NO = "1031183832";
    private static final String ACCOUNT_NAME = "HEALTHY PET";

    @Override
    public String getMethodCode() {
        return "VIETQR";
    }

    @Override
    public String getDisplayName() {
        return "Chuyển khoản Ngân hàng (Mã VietQR)";
    }

    @Override
    public String buildPaymentInfoOrQrUrl(MedicalHistory medicalHistory) {
        BigDecimal cost = (medicalHistory != null && medicalHistory.getCost() != null)
                ? medicalHistory.getCost()
                : BigDecimal.ZERO;
        Long id = (medicalHistory != null && medicalHistory.getId() != null)
                ? medicalHistory.getId()
                : 101L;
        String addInfo = "HPET" + id;

        return "https://img.vietqr.io/image/" + BANK_ID + "-" + ACCOUNT_NO
                + "-compact2.png?amount=" + cost.toPlainString()
                + "&addInfo=" + addInfo
                + "&accountName=" + ACCOUNT_NAME;
    }

    @Override
    public View buildPreviewView(Fragment fragment, MedicalHistory medicalHistory) {
        Context context = fragment.requireContext();
        String amountFormatted = CurrencyUtils.formatVND(medicalHistory.getCost());
        String qrUrl = buildPaymentInfoOrQrUrl(medicalHistory);
        float density = context.getResources().getDisplayMetrics().density;
        int pad = Math.round(18 * density);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setPadding(pad, Math.round(12 * density), pad, Math.round(8 * density));

        TextView tvAmountBadge = new TextView(context);
        tvAmountBadge.setText("Số tiền: " + amountFormatted + "  •  CK: HPET" + medicalHistory.getId());
        tvAmountBadge.setTextSize(13f);
        tvAmountBadge.setTypeface(Typeface.DEFAULT_BOLD);
        tvAmountBadge.setTextColor(ContextCompat.getColor(context, R.color.stitch_on_secondary_container));
        tvAmountBadge.setBackgroundResource(R.drawable.bg_stitch_pill_secondary);
        tvAmountBadge.setPadding(Math.round(14 * density), Math.round(6 * density),
                Math.round(14 * density), Math.round(6 * density));
        container.addView(tvAmountBadge);

        TextView tvGuide = new TextView(context);
        tvGuide.setText("Mở ứng dụng Ngân hàng bất kỳ và quét mã VietQR bên dưới:");
        tvGuide.setTextSize(13f);
        tvGuide.setGravity(Gravity.CENTER);
        tvGuide.setTextColor(ContextCompat.getColor(context, R.color.stitch_on_surface_variant));
        tvGuide.setPadding(0, Math.round(10 * density), 0, Math.round(10 * density));
        container.addView(tvGuide);

        ImageView ivQr = new ImageView(context);
        int qrSize = Math.round(236 * density);
        LinearLayout.LayoutParams qrParams = new LinearLayout.LayoutParams(qrSize, qrSize);
        qrParams.gravity = Gravity.CENTER_HORIZONTAL;
        ivQr.setLayoutParams(qrParams);
        ivQr.setScaleType(ImageView.ScaleType.FIT_CENTER);

        GradientDrawable qrFrame = new GradientDrawable();
        qrFrame.setColor(Color.WHITE);
        qrFrame.setCornerRadius(16 * density);
        qrFrame.setStroke(Math.max(1, Math.round(1.2f * density)),
                ContextCompat.getColor(context, R.color.stitch_outline_variant));
        ivQr.setBackground(qrFrame);

        int qrPad = Math.round(10 * density);
        ivQr.setPadding(qrPad, qrPad, qrPad, qrPad);

        Bitmap fallbackQr = createFallbackQrBitmap(400);
        ivQr.setImageBitmap(fallbackQr);
        Glide.with(fragment)
                .load(qrUrl)
                .placeholder(ivQr.getDrawable())
                .error(ivQr.getDrawable())
                .into(ivQr);
        container.addView(ivQr);

        TextView tvBankInfo = new TextView(context);
        tvBankInfo.setText("Vietcombank (VCB) • " + ACCOUNT_NO + " • " + ACCOUNT_NAME);
        tvBankInfo.setTextSize(12f);
        tvBankInfo.setTypeface(Typeface.DEFAULT_BOLD);
        tvBankInfo.setTextColor(ContextCompat.getColor(context, R.color.stitch_primary));
        tvBankInfo.setGravity(Gravity.CENTER);
        tvBankInfo.setPadding(0, Math.round(10 * density), 0, 0);
        container.addView(tvBankInfo);

        return container;
    }

    @Override
    public String executePayment(Context context, MedicalHistory medicalHistory) {
        if (medicalHistory != null) {
            medicalHistory.setPaymentStatus("PAID");
            medicalHistory.setPaymentMethod(getMethodCode());
            return "Đã thanh toán " + CurrencyUtils.formatVND(medicalHistory.getCost())
                    + " thành công qua Mã VietQR (Nội dung CK: HPET" + medicalHistory.getId() + ")";
        }
        return "Đã hoàn thành thanh toán VietQR!";
    }

    private Bitmap createFallbackQrBitmap(int sizePx) {
        int grid = 21;
        Bitmap bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        canvas.drawColor(Color.WHITE);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.parseColor("#181C1C"));
        float cell = (float) sizePx / (grid + 2);

        boolean[][] pattern = new boolean[grid][grid];
        drawFinderPattern(pattern, 0, 0);
        drawFinderPattern(pattern, grid - 7, 0);
        drawFinderPattern(pattern, 0, grid - 7);

        for (int r = 0; r < grid; r++) {
            for (int c = 0; c < grid; c++) {
                boolean inFinder = (r < 8 && c < 8) || (r < 8 && c >= grid - 8) || (r >= grid - 8 && c < 8);
                if (!inFinder) {
                    pattern[r][c] = ((r * 7 + c * 13 + r * c) % 3 == 0) || (r == 6 || c == 6) && ((r + c) % 2 == 0);
                }
                if (pattern[r][c]) {
                    float left = (c + 1) * cell;
                    float top = (r + 1) * cell;
                    canvas.drawRect(left, top, left + cell, top + cell, paint);
                }
            }
        }
        return bmp;
    }

    private void drawFinderPattern(boolean[][] pattern, int startC, int startR) {
        for (int r = 0; r < 7; r++) {
            for (int c = 0; c < 7; c++) {
                if (r == 0 || r == 6 || c == 0 || c == 6 || (r >= 2 && r <= 4 && c >= 2 && c <= 4)) {
                    pattern[startR + r][startC + c] = true;
                }
            }
        }
    }
}
