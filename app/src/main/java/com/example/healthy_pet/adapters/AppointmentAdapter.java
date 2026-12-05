package com.example.healthy_pet.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.example.healthy_pet.R;
import com.example.healthy_pet.databinding.ItemAppointmentBinding;
import com.example.healthy_pet.models.Appointment;
import com.example.healthy_pet.utils.CurrencyUtils;
import java.util.List;

/**
 * Adapter hiển thị danh sách Lịch khám (Appointments) chuẩn Google Stitch
 * cho cả User (NV 5b) và Admin (NV 7), thích ứng Light Mode & Dark Mode.
 */
public class AppointmentAdapter extends RecyclerView.Adapter<AppointmentAdapter.AppointmentViewHolder> {

    public interface OnAppointmentActionListener {
        void onApprove(Appointment appointment);
        void onReject(Appointment appointment);
        void onComplete(Appointment appointment);
        void onCancel(Appointment appointment);
    }

    private List<Appointment> appointmentList;
    private final boolean isAdminMode;
    private final OnAppointmentActionListener listener;

    public AppointmentAdapter(List<Appointment> appointmentList, boolean isAdminMode, OnAppointmentActionListener listener) {
        this.appointmentList = appointmentList;
        this.isAdminMode = isAdminMode;
        this.listener = listener;
    }

    public void updateData(List<Appointment> newList) {
        this.appointmentList = newList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public AppointmentViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemAppointmentBinding binding = ItemAppointmentBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false
        );
        return new AppointmentViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull AppointmentViewHolder holder, int position) {
        Appointment item = appointmentList.get(position);
        holder.bind(item, isAdminMode, listener);
    }

    @Override
    public int getItemCount() {
        return appointmentList != null ? appointmentList.size() : 0;
    }

    public static class AppointmentViewHolder extends RecyclerView.ViewHolder {
        private final ItemAppointmentBinding binding;

        public AppointmentViewHolder(@NonNull ItemAppointmentBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        public void bind(Appointment item, boolean isAdminMode, OnAppointmentActionListener listener) {
            String petDisplayName = item.getPetName() != null && !item.getPetName().isEmpty()
                    ? item.getPetName()
                    : "Thú cưng #" + item.getPetId();
            binding.tvPetName.setText("Ca #" + item.getId() + " • " + petDisplayName);

            binding.tvServiceType.setText("Dịch vụ: " + item.getServiceType());

            String clinicDisplayName = item.getClinicName() != null && !item.getClinicName().isEmpty()
                    ? item.getClinicName()
                    : "Chi nhánh #" + item.getClinicId();
            binding.tvClinicName.setText("Chi nhánh: " + clinicDisplayName);

            String timeStr = item.getAppointmentTime() != null ? item.getAppointmentTime() : "";
            binding.tvDateTime.setText("Thời gian: " + timeStr);

            String costDisplay;
            if (item.getEstimatedCost() != null && item.getEstimatedCost().compareTo(java.math.BigDecimal.ZERO) > 0) {
                costDisplay = CurrencyUtils.formatVND(item.getEstimatedCost());
            } else if (item.getServiceType() != null && item.getServiceType().toLowerCase().contains("chích ngừa")) {
                costDisplay = "Giá tùy theo loại mũi tiêm";
            } else {
                costDisplay = "Giá tùy theo thú cưng";
            }
            binding.tvEstimatedCost.setText("Chi phí dự kiến: " + costDisplay);

            String noteStr = item.getNote() != null ? item.getNote() : "";
            binding.tvReason.setText("Ghi chú: " + noteStr);

            configureStatusBadge(binding.tvStatusBadge, item.getStatus());

            String status = item.getStatus() != null ? item.getStatus() : "PENDING";

            if (isAdminMode) {
                if ("PENDING".equals(status)) {
                    binding.layoutActions.setVisibility(View.VISIBLE);
                    binding.btnApprove.setVisibility(View.VISIBLE);
                    binding.btnReject.setVisibility(View.VISIBLE);
                    binding.btnReject.setText("Từ chối");
                    binding.btnComplete.setVisibility(View.GONE);

                    binding.btnApprove.setOnClickListener(v -> {
                        if (listener != null) listener.onApprove(item);
                    });
                    binding.btnReject.setOnClickListener(v -> {
                        if (listener != null) listener.onReject(item);
                    });
                } else if ("CONFIRMED".equals(status)) {
                    binding.layoutActions.setVisibility(View.VISIBLE);
                    binding.btnApprove.setVisibility(View.GONE);
                    binding.btnReject.setVisibility(View.GONE);
                    binding.btnComplete.setVisibility(View.VISIBLE);

                    binding.btnComplete.setOnClickListener(v -> {
                        if (listener != null) listener.onComplete(item);
                    });
                } else {
                    binding.layoutActions.setVisibility(View.GONE);
                }
            } else {
                if ("PENDING".equals(status) || "CONFIRMED".equals(status)) {
                    binding.layoutActions.setVisibility(View.VISIBLE);
                    binding.btnApprove.setVisibility(View.GONE);
                    binding.btnComplete.setVisibility(View.GONE);
                    binding.btnReject.setVisibility(View.VISIBLE);
                    binding.btnReject.setText("Hủy lịch hẹn");

                    binding.btnReject.setOnClickListener(v -> {
                        if (listener != null) listener.onCancel(item);
                    });
                } else {
                    binding.layoutActions.setVisibility(View.GONE);
                }
            }
        }

        private void configureStatusBadge(TextView tvStatus, String status) {
            Context ctx = tvStatus.getContext();
            String currentStatus = status != null ? status : "PENDING";
            switch (currentStatus) {
                case "PENDING":
                    tvStatus.setText("CHỜ DUYỆT");
                    tvStatus.setBackgroundResource(R.drawable.bg_stitch_pill_tertiary);
                    tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_tertiary_container));
                    break;
                case "CONFIRMED":
                    tvStatus.setText("ĐÃ DUYỆT");
                    tvStatus.setBackgroundResource(R.drawable.bg_stitch_pill_primary);
                    tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_primary_container));
                    break;
                case "COMPLETED":
                    tvStatus.setText("ĐÃ KHÁM & KÊ ĐƠN");
                    tvStatus.setBackgroundResource(R.drawable.bg_stitch_pill_secondary);
                    tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_secondary_container));
                    break;
                case "CANCELLED":
                    tvStatus.setText("ĐÃ HỦY");
                    tvStatus.setBackgroundResource(R.drawable.bg_stitch_pill_error);
                    tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_error_container));
                    break;
                default:
                    tvStatus.setText(currentStatus);
                    tvStatus.setBackgroundResource(R.drawable.bg_badge_slate);
                    tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_surface_variant));
                    break;
            }
        }
    }
}
