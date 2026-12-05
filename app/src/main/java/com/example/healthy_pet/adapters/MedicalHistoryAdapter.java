package com.example.healthy_pet.adapters;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.example.healthy_pet.R;
import com.example.healthy_pet.databinding.ItemMedicalHistoryBinding;
import com.example.healthy_pet.models.MedicalHistory;
import com.example.healthy_pet.utils.CurrencyUtils;
import java.util.List;

/**
 * Adapter hiển thị danh sách Bệnh án & Lịch sử khám chuẩn Google Stitch (UI_Payment_User).
 * Hỗ trợ chạm ảnh đơn thuốc để xem phóng to và thích ứng Light Mode & Dark Mode.
 */
public class MedicalHistoryAdapter extends RecyclerView.Adapter<MedicalHistoryAdapter.MedicalHistoryViewHolder> {

    public interface OnPayClickListener {
        void onPay(MedicalHistory history);
    }

    private List<MedicalHistory> historyList;
    private final OnPayClickListener payListener;

    public MedicalHistoryAdapter(List<MedicalHistory> historyList, OnPayClickListener payListener) {
        this.historyList = historyList;
        this.payListener = payListener;
    }

    public void updateData(List<MedicalHistory> newList) {
        this.historyList = newList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public MedicalHistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemMedicalHistoryBinding binding = ItemMedicalHistoryBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new MedicalHistoryViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull MedicalHistoryViewHolder holder, int position) {
        MedicalHistory item = historyList.get(position);
        holder.bind(item, payListener);
    }

    @Override
    public int getItemCount() {
        return historyList != null ? historyList.size() : 0;
    }

    public static class MedicalHistoryViewHolder extends RecyclerView.ViewHolder {
        private final ItemMedicalHistoryBinding binding;

        public MedicalHistoryViewHolder(@NonNull ItemMedicalHistoryBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        public void bind(MedicalHistory item, OnPayClickListener payListener) {
            Context context = itemView.getContext();
            String petDisplayName = item.getPetName() != null && !item.getPetName().isEmpty()
                    ? item.getPetName()
                    : "Thú cưng #" + item.getPetId();
            String dateStr = item.getVisitDate() != null ? item.getVisitDate() : "";
            binding.tvPetNameAndDate.setText(petDisplayName + " • " + dateStr);

            binding.tvSymptoms.setText("Triệu chứng: " + item.getSymptoms());
            binding.tvDiagnosis.setText("Chẩn đoán: " + item.getDiagnosis());
            binding.tvPrescription.setText("Đơn thuốc: " + item.getPrescription());
            binding.tvCost.setText("Viện phí: " + CurrencyUtils.formatVND(item.getCost()));

            configurePaymentBadge(binding.tvPaymentBadge, item.getPaymentStatus(), item.getPaymentMethod());

            String rawUrl = item.getPrescriptionUrl() != null ? item.getPrescriptionUrl().trim() : "";
            boolean isFakeDemoUrl = rawUrl.contains("res.cloudinary.com/demo/");
            if (!rawUrl.isEmpty() && !isFakeDemoUrl) {
                binding.ivPrescription.setVisibility(View.VISIBLE);
                Glide.with(context)
                        .load(rawUrl)
                        .listener(new com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable>() {
                            @Override
                            public boolean onLoadFailed(@androidx.annotation.Nullable com.bumptech.glide.load.engine.GlideException e, Object model, com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target, boolean isFirstResource) {
                                binding.ivPrescription.setVisibility(View.GONE);
                                return true;
                            }

                            @Override
                            public boolean onResourceReady(android.graphics.drawable.Drawable resource, Object model, com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable> target, com.bumptech.glide.load.DataSource dataSource, boolean isFirstResource) {
                                return false;
                            }
                        })
                        .into(binding.ivPrescription);

                binding.ivPrescription.setOnClickListener(v -> showPrescriptionZoomDialog(context, rawUrl, petDisplayName));
            } else {
                binding.ivPrescription.setVisibility(View.GONE);
                binding.ivPrescription.setOnClickListener(null);
            }

            if ("UNPAID".equals(item.getPaymentStatus())) {
                binding.btnPay.setVisibility(View.VISIBLE);
                binding.btnPay.setText("Thanh toán Viện phí (" + CurrencyUtils.formatVND(item.getCost()) + ")");
                binding.btnPay.setOnClickListener(v -> {
                    if (payListener != null) payListener.onPay(item);
                });
            } else {
                binding.btnPay.setVisibility(View.GONE);
            }
        }

        private void configurePaymentBadge(TextView badge, String status, String method) {
            Context ctx = badge.getContext();
            if ("PAID".equals(status)) {
                String methodText = "VIETQR".equals(method) ? "VIETQR" : "TIỀN MẶT";
                badge.setText("ĐÃ TT (" + methodText + ")");
                badge.setBackgroundResource(R.drawable.bg_stitch_pill_secondary);
                badge.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_secondary_container));
            } else {
                badge.setText("CHƯA THANH TOÁN");
                badge.setBackgroundResource(R.drawable.bg_stitch_pill_error);
                badge.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_error_container));
            }
        }

        private void showPrescriptionZoomDialog(Context context, String imageUrl, String petName) {
            float density = context.getResources().getDisplayMetrics().density;
            int pad = Math.round(16 * density);
            int height = Math.round(360 * density);

            LinearLayout box = new LinearLayout(context);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setPadding(pad, pad, pad, pad);

            ImageView ivZoom = new ImageView(context);
            ivZoom.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, height));
            ivZoom.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Glide.with(context).load(imageUrl).into(ivZoom);
            box.addView(ivZoom);

            new AlertDialog.Builder(context)
                    .setTitle("Đơn thuốc: " + petName)
                    .setView(box)
                    .setPositiveButton("Đóng", null)
                    .show();
        }
    }
}
