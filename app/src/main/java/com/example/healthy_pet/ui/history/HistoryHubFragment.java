package com.example.healthy_pet.ui.history;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.example.healthy_pet.R;
import com.example.healthy_pet.adapters.MedicalHistoryAdapter;
import com.example.healthy_pet.api.AppointmentMedicalApi;
import com.example.healthy_pet.api.PetWeightApi;
import com.example.healthy_pet.api.RetrofitClient;
import com.example.healthy_pet.api.VaccinationApi;
import com.example.healthy_pet.models.Appointment;
import com.example.healthy_pet.models.MedicalHistory;
import com.example.healthy_pet.models.Pet;
import com.example.healthy_pet.models.User;
import com.example.healthy_pet.models.VaccinationRecord;
import com.example.healthy_pet.repository.AppointmentRepository;
import com.example.healthy_pet.repository.MedicalHistoryRepository;
import com.example.healthy_pet.utils.CurrencyUtils;
import com.example.healthy_pet.utils.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Trang Lịch sử tổng hợp các nghiệp vụ đã xử lý cho cả USER và ADMIN:
 * - Tag 1: Sổ tiêm chủng (lọc theo thú cưng, thống kê mũi tiêm & ảnh dấu mộc)
 * - Tag 2: Đặt lịch / Lịch khám đã xử lý (CONFIRMED, COMPLETED, CANCELLED)
 * - Tag 3: Bệnh án đã thanh toán (chỉ hiển thị hồ sơ PAID)
 */
public class HistoryHubFragment extends Fragment {

    private static final String ARG_IS_ADMIN = "is_admin_mode";
    private static final int TAB_VACCINE = 0;
    private static final int TAB_BOOKING = 1;
    private static final int TAB_MEDICAL = 2;

    private boolean isAdminMode;
    private int currentTab = TAB_VACCINE;
    private SessionManager sessionManager;
    private PetWeightApi petWeightApi;
    private VaccinationApi vaccinationApi;
    private AppointmentMedicalApi appointmentMedicalApi;

    private ProgressBar progressBar;
    private MaterialButton btnTabVaccine;
    private MaterialButton btnTabBooking;
    private MaterialButton btnTabMedical;

    private View sectionVaccine;
    private View sectionBooking;
    private View sectionMedical;

    // Section 1: Tiêm chủng
    private Spinner spPetFilter;
    private TextView tvTotalVaccines;
    private TextView tvUpcomingVaccines;
    private TextView tvVaccineEmpty;
    private LinearLayout layoutVaccineList;

    // Section 2: Lịch hẹn đã xử lý
    private TextView tvBookingHeader;
    private TextView tvBookingCount;
    private TextView tvBookingEmpty;
    private LinearLayout layoutBookingList;

    // Section 3: Bệnh án đã thanh toán
    private TextView tvMedicalCount;
    private TextView tvMedicalTotalPaid;
    private TextView tvMedicalEmpty;
    private RecyclerView rvMedical;
    private MedicalHistoryAdapter medicalAdapter;

    private final List<Pet> loadedPets = new ArrayList<>();
    private final Map<Long, String> petNameMap = new HashMap<>();
    private final List<VaccinationRecord> allVaccinations = new ArrayList<>();
    private final List<Appointment> processedAppointments = new ArrayList<>();
    private final List<MedicalHistory> paidMedicalHistories = new ArrayList<>();
    private Long selectedPetIdFilter = null; // null = Tất cả thú cưng
    private int pendingRequests = 0;

    public static HistoryHubFragment newInstance(boolean isAdminMode) {
        HistoryHubFragment fragment = new HistoryHubFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_IS_ADMIN, isAdminMode);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionManager = new SessionManager(requireContext());
        if (getArguments() != null && getArguments().containsKey(ARG_IS_ADMIN)) {
            isAdminMode = getArguments().getBoolean(ARG_IS_ADMIN, false);
        } else {
            isAdminMode = "ADMIN".equalsIgnoreCase(sessionManager.getRole());
        }
        petWeightApi = RetrofitClient.getPetWeightApi();
        vaccinationApi = RetrofitClient.getVaccinationApi();
        appointmentMedicalApi = RetrofitClient.getAppointmentMedicalApi();
        AppointmentRepository.getInstance().initContext(requireContext());
        MedicalHistoryRepository.getInstance().initContext(requireContext());
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_history_hub, container, false);

        bindViews(view);
        applyRoleHeaderTheme(view);
        setupListeners(view);
        switchTab(TAB_VACCINE);
        loadAllHistoryData();

        return view;
    }

    private void bindViews(View view) {
        progressBar = view.findViewById(R.id.progressHistoryHub);
        btnTabVaccine = view.findViewById(R.id.btnHistoryTabVaccine);
        btnTabBooking = view.findViewById(R.id.btnHistoryTabBooking);
        btnTabMedical = view.findViewById(R.id.btnHistoryTabMedical);

        sectionVaccine = view.findViewById(R.id.sectionHistoryVaccine);
        sectionBooking = view.findViewById(R.id.sectionHistoryBooking);
        sectionMedical = view.findViewById(R.id.sectionHistoryMedical);

        spPetFilter = view.findViewById(R.id.spHistoryPetFilter);
        tvTotalVaccines = view.findViewById(R.id.tvHistoryTotalVaccines);
        tvUpcomingVaccines = view.findViewById(R.id.tvHistoryUpcomingVaccines);
        tvVaccineEmpty = view.findViewById(R.id.tvHistoryVaccineEmpty);
        layoutVaccineList = view.findViewById(R.id.layoutHistoryVaccineList);

        tvBookingHeader = view.findViewById(R.id.tvHistoryBookingHeader);
        tvBookingCount = view.findViewById(R.id.tvHistoryBookingCount);
        tvBookingEmpty = view.findViewById(R.id.tvHistoryBookingEmpty);
        layoutBookingList = view.findViewById(R.id.layoutHistoryBookingList);

        tvMedicalCount = view.findViewById(R.id.tvHistoryMedicalCount);
        tvMedicalTotalPaid = view.findViewById(R.id.tvHistoryMedicalTotalPaid);
        tvMedicalEmpty = view.findViewById(R.id.tvHistoryMedicalEmpty);
        rvMedical = view.findViewById(R.id.rvHistoryMedical);

        rvMedical.setLayoutManager(new LinearLayoutManager(requireContext()));
        medicalAdapter = new MedicalHistoryAdapter(paidMedicalHistories, null);
        rvMedical.setAdapter(medicalAdapter);
    }

    private void applyRoleHeaderTheme(View view) {
        View header = view.findViewById(R.id.headerHistoryHub);
        TextView tvTitle = view.findViewById(R.id.tvHistoryHubTitle);
        TextView tvAdminBadge = view.findViewById(R.id.tvHistoryAdminBadge);
        MaterialButton btnBack = view.findViewById(R.id.btnHistoryBack);
        MaterialButton btnRefresh = view.findViewById(R.id.btnHistoryRefresh);

        if (isAdminMode) {
            header.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.stitch_header_admin));
            ColorStateList adminActionTint = ContextCompat.getColorStateList(
                    requireContext(), R.color.stitch_header_admin_action);
            btnBack.setBackgroundTintList(adminActionTint);
            btnRefresh.setBackgroundTintList(adminActionTint);
            tvAdminBadge.setVisibility(View.VISIBLE);
            tvTitle.setText("Lịch sử hệ thống");
            btnTabBooking.setText("Lịch khám");
            tvBookingHeader.setText("Ca khám đã hoàn tất & đã hủy");
        } else {
            header.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.stitch_header_user));
            ColorStateList userActionTint = ContextCompat.getColorStateList(
                    requireContext(), R.color.stitch_header_user_action);
            btnBack.setBackgroundTintList(userActionTint);
            btnRefresh.setBackgroundTintList(userActionTint);
            tvAdminBadge.setVisibility(View.GONE);
            tvTitle.setText("Lịch sử");
            btnTabBooking.setText("Đặt lịch");
            tvBookingHeader.setText("Lịch hẹn đã hoàn tất & đã hủy");
        }
    }

    private void setupListeners(View view) {
        view.findViewById(R.id.btnHistoryBack).setOnClickListener(v ->
                requireActivity().getOnBackPressedDispatcher().onBackPressed());

        view.findViewById(R.id.btnHistoryRefresh).setOnClickListener(v -> {
            Toast.makeText(getContext(), "Đang đồng bộ lịch sử...", Toast.LENGTH_SHORT).show();
            loadAllHistoryData();
        });

        btnTabVaccine.setOnClickListener(v -> switchTab(TAB_VACCINE));
        btnTabBooking.setOnClickListener(v -> switchTab(TAB_BOOKING));
        btnTabMedical.setOnClickListener(v -> switchTab(TAB_MEDICAL));

        spPetFilter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View itemView, int position, long id) {
                if (position <= 0 || position - 1 >= loadedPets.size()) {
                    selectedPetIdFilter = null;
                } else {
                    selectedPetIdFilter = loadedPets.get(position - 1).getId();
                }
                renderVaccinationSection();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                selectedPetIdFilter = null;
                renderVaccinationSection();
            }
        });
    }

    private void switchTab(int tab) {
        currentTab = tab;
        sectionVaccine.setVisibility(tab == TAB_VACCINE ? View.VISIBLE : View.GONE);
        sectionBooking.setVisibility(tab == TAB_BOOKING ? View.VISIBLE : View.GONE);
        sectionMedical.setVisibility(tab == TAB_MEDICAL ? View.VISIBLE : View.GONE);

        styleTabButton(btnTabVaccine, tab == TAB_VACCINE);
        styleTabButton(btnTabBooking, tab == TAB_BOOKING);
        styleTabButton(btnTabMedical, tab == TAB_MEDICAL);
    }

    private void styleTabButton(MaterialButton btn, boolean active) {
        Context ctx = requireContext();
        if (active) {
            btn.setBackgroundTintList(ContextCompat.getColorStateList(ctx, R.color.stitch_primary_solid));
            btn.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_primary_solid));
        } else {
            btn.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
            btn.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_surface_variant));
        }
    }

    private void beginLoading() {
        pendingRequests++;
        if (progressBar != null) {
            progressBar.setVisibility(View.VISIBLE);
        }
    }

    private void endLoading() {
        pendingRequests = Math.max(0, pendingRequests - 1);
        if (progressBar != null && pendingRequests == 0) {
            progressBar.setVisibility(View.GONE);
        }
    }

    private void loadAllHistoryData() {
        loadPetsAndVaccinations();
        loadProcessedAppointments();
        loadPaidMedicalHistories();
    }

    // ==================== 1. TẢI THÚ CƯNG & SỔ TIÊM CHỦNG ====================

    private void loadPetsAndVaccinations() {
        beginLoading();
        Long userId = sessionManager.getUserId();
        Call<List<Pet>> petsCall = isAdminMode
                ? petWeightApi.searchAllPets(null, null, null)
                : petWeightApi.getPetsByUser(userId);

        petsCall.enqueue(new Callback<List<Pet>>() {
            @Override
            public void onResponse(@NonNull Call<List<Pet>> call, @NonNull Response<List<Pet>> response) {
                if (!isAdded()) return;
                endLoading();
                loadedPets.clear();
                petNameMap.clear();
                if (response.isSuccessful() && response.body() != null) {
                    loadedPets.addAll(response.body());
                    for (Pet pet : loadedPets) {
                        if (pet != null && pet.getId() != null) {
                            String label = pet.getName() != null ? pet.getName() : ("Thú cưng #" + pet.getId());
                            if (pet.getSpecies() != null && !pet.getSpecies().trim().isEmpty()) {
                                label += " (" + pet.getSpecies().trim() + ")";
                            }
                            petNameMap.put(pet.getId(), label);
                        }
                    }
                }
                bindPetFilterSpinner();
                loadVaccinationsAfterPets();
            }

            @Override
            public void onFailure(@NonNull Call<List<Pet>> call, @NonNull Throwable t) {
                if (!isAdded()) return;
                endLoading();
                bindPetFilterSpinner();
                loadVaccinationsAfterPets();
            }
        });
    }

    private void bindPetFilterSpinner() {
        if (!isAdded() || spPetFilter == null) return;
        List<String> labels = new ArrayList<>();
        labels.add("Tất cả thú cưng (" + loadedPets.size() + ")");
        for (Pet pet : loadedPets) {
            labels.add(getPetLabel(pet.getId()));
        }
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_item, labels);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spPetFilter.setAdapter(spinnerAdapter);
    }

    private String getPetLabel(@Nullable Long petId) {
        if (petId == null) return "Thú cưng";
        String mapped = petNameMap.get(petId);
        return mapped != null ? mapped : ("Thú cưng #" + petId);
    }

    private void loadVaccinationsAfterPets() {
        if (isAdminMode) {
            beginLoading();
            vaccinationApi.getAllVaccinations().enqueue(new Callback<List<VaccinationRecord>>() {
                @Override
                public void onResponse(@NonNull Call<List<VaccinationRecord>> call, @NonNull Response<List<VaccinationRecord>> response) {
                    if (!isAdded()) return;
                    endLoading();
                    allVaccinations.clear();
                    if (response.isSuccessful() && response.body() != null) {
                        allVaccinations.addAll(response.body());
                    }
                    renderVaccinationSection();
                }

                @Override
                public void onFailure(@NonNull Call<List<VaccinationRecord>> call, @NonNull Throwable t) {
                    if (!isAdded()) return;
                    endLoading();
                    renderVaccinationSection();
                }
            });
            return;
        }

        if (loadedPets.isEmpty()) {
            allVaccinations.clear();
            renderVaccinationSection();
            return;
        }

        // User: tải lịch sử tiêm của tất cả thú cưng thuộc User
        allVaccinations.clear();
        AtomicInteger remaining = new AtomicInteger(loadedPets.size());
        beginLoading();
        for (Pet pet : loadedPets) {
            if (pet == null || pet.getId() == null) {
                if (remaining.decrementAndGet() == 0) {
                    endLoading();
                    renderVaccinationSection();
                }
                continue;
            }
            vaccinationApi.getVaccinationsByPet(pet.getId()).enqueue(new Callback<List<VaccinationRecord>>() {
                @Override
                public void onResponse(@NonNull Call<List<VaccinationRecord>> call, @NonNull Response<List<VaccinationRecord>> response) {
                    if (!isAdded()) return;
                    if (response.isSuccessful() && response.body() != null) {
                        synchronized (allVaccinations) {
                            allVaccinations.addAll(response.body());
                        }
                    }
                    if (remaining.decrementAndGet() == 0) {
                        endLoading();
                        renderVaccinationSection();
                    }
                }

                @Override
                public void onFailure(@NonNull Call<List<VaccinationRecord>> call, @NonNull Throwable t) {
                    if (!isAdded()) return;
                    if (remaining.decrementAndGet() == 0) {
                        endLoading();
                        renderVaccinationSection();
                    }
                }
            });
        }
    }

    private void renderVaccinationSection() {
        if (!isAdded() || layoutVaccineList == null) return;
        layoutVaccineList.removeAllViews();

        List<VaccinationRecord> filtered = new ArrayList<>();
        for (VaccinationRecord record : allVaccinations) {
            if (record == null) continue;
            if (selectedPetIdFilter == null || selectedPetIdFilter.equals(record.getPetId())) {
                filtered.add(record);
            }
        }

        String todayStr = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        int upcomingCount = 0;
        for (VaccinationRecord r : filtered) {
            if (r.getNextDueDate() != null && !r.getNextDueDate().trim().isEmpty()
                    && r.getNextDueDate().trim().compareTo(todayStr) >= 0) {
                upcomingCount++;
            }
        }

        tvTotalVaccines.setText(String.valueOf(filtered.size()));
        tvUpcomingVaccines.setText(String.valueOf(upcomingCount));

        if (filtered.isEmpty()) {
            tvVaccineEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvVaccineEmpty.setVisibility(View.GONE);

        for (VaccinationRecord record : filtered) {
            layoutVaccineList.addView(buildVaccinationCard(record));
        }
    }

    private View buildVaccinationCard(VaccinationRecord record) {
        Context ctx = requireContext();
        MaterialCardView card = new MaterialCardView(ctx);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(10);
        card.setLayoutParams(cardParams);
        card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.stitch_surface_card));
        card.setRadius(dp(16));
        card.setCardElevation(0f);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ContextCompat.getColor(ctx, R.color.stitch_outline_variant));

        LinearLayout inner = new LinearLayout(ctx);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(14), dp(14), dp(14));

        // Dòng tiêu đề + Badge thú cưng
        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvName = new TextView(ctx);
        tvName.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvName.setText(record.getVaccineName() != null ? record.getVaccineName() : "Mũi tiêm phòng");
        tvName.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_surface));
        tvName.setTextSize(15f);
        tvName.setTypeface(Typeface.DEFAULT_BOLD);
        topRow.addView(tvName);

        String petLabel = petNameMap.get(record.getPetId());
        if (petLabel == null) {
            petLabel = "Bé #" + record.getPetId();
        }
        TextView tvPetPill = new TextView(ctx);
        tvPetPill.setText(petLabel);
        tvPetPill.setTextSize(11f);
        tvPetPill.setTypeface(Typeface.DEFAULT_BOLD);
        tvPetPill.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_secondary_container));
        tvPetPill.setBackgroundResource(R.drawable.bg_stitch_pill_secondary);
        tvPetPill.setPadding(dp(10), dp(3), dp(10), dp(3));
        topRow.addView(tvPetPill);
        inner.addView(topRow);

        inner.addView(buildDetailLine("Ngày tiêm: " + safeText(record.getInjectionDate()), R.color.stitch_on_surface_variant));
        if (record.getNextDueDate() != null && !record.getNextDueDate().trim().isEmpty()) {
            inner.addView(buildDetailLine("Nhắc mũi kế tiếp: " + record.getNextDueDate().trim(), R.color.stitch_primary));
        }
        if (record.getClinicName() != null && !record.getClinicName().trim().isEmpty()) {
            inner.addView(buildDetailLine("Cơ sở tiêm: " + record.getClinicName().trim(), R.color.stitch_on_surface_variant));
        }

        // Ảnh dấu mộc nếu có
        String rawStamp = record.getStampImageUrl() != null ? record.getStampImageUrl().trim() : "";
        if (!rawStamp.isEmpty()) {
            String resolvedUrl = resolveImageUrl(rawStamp);
            ImageView ivStamp = new ImageView(ctx);
            LinearLayout.LayoutParams imgParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(150));
            imgParams.topMargin = dp(10);
            ivStamp.setLayoutParams(imgParams);
            ivStamp.setScaleType(ImageView.ScaleType.CENTER_CROP);
            ivStamp.setBackgroundResource(R.drawable.bg_stitch_input_surface);
            Glide.with(ctx).load(resolvedUrl).into(ivStamp);
            ivStamp.setOnClickListener(v -> showZoomImageDialog("Ảnh dấu mộc: " + safeText(record.getVaccineName()), resolvedUrl));
            inner.addView(ivStamp);
        }

        card.addView(inner);
        return card;
    }

    // ==================== 2. TẢI LỊCH HẸN ĐÃ XỬ LÝ ====================

    private void loadProcessedAppointments() {
        Long userId = sessionManager.getUserId();
        List<Appointment> cached = isAdminMode
                ? AppointmentRepository.getInstance().getAllAppointments()
                : AppointmentRepository.getInstance().getUserAppointments(userId);
        filterAndRenderAppointments(cached);

        beginLoading();
        Call<List<Appointment>> call = isAdminMode
                ? appointmentMedicalApi.getAllAppointments()
                : appointmentMedicalApi.getUserAppointments(userId);

        call.enqueue(new Callback<List<Appointment>>() {
            @Override
            public void onResponse(@NonNull Call<List<Appointment>> call, @NonNull Response<List<Appointment>> response) {
                if (!isAdded()) return;
                endLoading();
                if (response.isSuccessful() && response.body() != null) {
                    if (isAdminMode) {
                        AppointmentRepository.getInstance().setAppointments(response.body());
                        filterAndRenderAppointments(AppointmentRepository.getInstance().getAllAppointments());
                    } else {
                        AppointmentRepository.getInstance().setUserAppointments(userId, response.body());
                        filterAndRenderAppointments(AppointmentRepository.getInstance().getUserAppointments(userId));
                    }
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<Appointment>> call, @NonNull Throwable t) {
                if (!isAdded()) return;
                endLoading();
            }
        });
    }

    private void filterAndRenderAppointments(List<Appointment> source) {
        if (!isAdded() || layoutBookingList == null) return;
        processedAppointments.clear();
        if (source != null) {
            for (Appointment apt : source) {
                if (apt == null) continue;
                String st = apt.getStatus() != null ? apt.getStatus().trim().toUpperCase(Locale.US) : "PENDING";
                if ("COMPLETED".equals(st) || "CANCELLED".equals(st)) {
                    processedAppointments.add(apt);
                }
            }
        }

        tvBookingCount.setText(processedAppointments.size() + " ca");
        layoutBookingList.removeAllViews();

        if (processedAppointments.isEmpty()) {
            tvBookingEmpty.setVisibility(View.VISIBLE);
            return;
        }
        tvBookingEmpty.setVisibility(View.GONE);

        for (Appointment apt : processedAppointments) {
            layoutBookingList.addView(buildAppointmentHistoryCard(apt));
        }
    }

    private View buildAppointmentHistoryCard(Appointment item) {
        Context ctx = requireContext();
        MaterialCardView card = new MaterialCardView(ctx);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(10);
        card.setLayoutParams(cardParams);
        card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.stitch_surface_card));
        card.setRadius(dp(16));
        card.setCardElevation(0f);
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ContextCompat.getColor(ctx, R.color.stitch_outline_variant));

        LinearLayout inner = new LinearLayout(ctx);
        inner.setOrientation(LinearLayout.VERTICAL);
        inner.setPadding(dp(14), dp(14), dp(14), dp(14));

        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        String petDisplay = (item.getPetName() != null && !item.getPetName().trim().isEmpty())
                ? item.getPetName().trim()
                : getPetLabel(item.getPetId());
        TextView tvTitle = new TextView(ctx);
        tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvTitle.setText("Ca #" + item.getId() + " • " + petDisplay);
        tvTitle.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_surface));
        tvTitle.setTextSize(15f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        topRow.addView(tvTitle);

        TextView tvStatus = new TextView(ctx);
        tvStatus.setTextSize(11f);
        tvStatus.setTypeface(Typeface.DEFAULT_BOLD);
        tvStatus.setPadding(dp(10), dp(3), dp(10), dp(3));
        String st = item.getStatus() != null ? item.getStatus().trim().toUpperCase(Locale.US) : "";
        switch (st) {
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
                tvStatus.setText(st);
                tvStatus.setBackgroundResource(R.drawable.bg_badge_slate);
                tvStatus.setTextColor(ContextCompat.getColor(ctx, R.color.stitch_on_surface_variant));
                break;
        }
        topRow.addView(tvStatus);
        inner.addView(topRow);

        inner.addView(buildDetailLine("Dịch vụ: " + safeText(item.getServiceType()), R.color.stitch_primary));
        String clinicLabel = (item.getClinicName() != null && !item.getClinicName().trim().isEmpty())
                ? item.getClinicName().trim()
                : "Chi nhánh #" + item.getClinicId();
        inner.addView(buildDetailLine("Chi nhánh: " + clinicLabel, R.color.stitch_on_surface_variant));
        inner.addView(buildDetailLine("Thời gian: " + safeText(item.getAppointmentTime()), R.color.stitch_on_surface_variant));

        if (item.getEstimatedCost() != null && item.getEstimatedCost().compareTo(BigDecimal.ZERO) > 0) {
            inner.addView(buildDetailLine("Chi phí dự kiến: " + CurrencyUtils.formatVND(item.getEstimatedCost()),
                    R.color.stitch_on_surface));
        }
        if (item.getNote() != null && !item.getNote().trim().isEmpty()) {
            inner.addView(buildDetailLine("Ghi chú: " + item.getNote().trim(), R.color.stitch_on_surface_variant));
        }

        card.addView(inner);
        return card;
    }

    // ==================== 3. TẢI BỆNH ÁN ĐÃ THANH TOÁN ====================

    private void loadPaidMedicalHistories() {
        Long userId = sessionManager.getUserId();
        if (!isAdminMode) {
            filterAndRenderPaidMedical(MedicalHistoryRepository.getInstance().getMedicalHistoriesByUser(userId));
            beginLoading();
            appointmentMedicalApi.getMedicalHistoriesByUser(userId).enqueue(new Callback<List<MedicalHistory>>() {
                @Override
                public void onResponse(@NonNull Call<List<MedicalHistory>> call, @NonNull Response<List<MedicalHistory>> response) {
                    if (!isAdded()) return;
                    endLoading();
                    if (response.isSuccessful() && response.body() != null) {
                        MedicalHistoryRepository.getInstance().setHistoriesForUser(userId, response.body());
                        filterAndRenderPaidMedical(MedicalHistoryRepository.getInstance().getMedicalHistoriesByUser(userId));
                    }
                }

                @Override
                public void onFailure(@NonNull Call<List<MedicalHistory>> call, @NonNull Throwable t) {
                    if (!isAdded()) return;
                    endLoading();
                }
            });
            return;
        }

        // Admin: hiển thị trước dữ liệu cache toàn hệ thống, đồng thời đồng bộ bệnh án từ danh sách khách hàng
        filterAndRenderPaidMedical(MedicalHistoryRepository.getInstance().getMedicalHistoriesByUser(null));
        beginLoading();
        RetrofitClient.getAuthUserApi().searchUsers(null, null).enqueue(new Callback<List<User>>() {
            @Override
            public void onResponse(@NonNull Call<List<User>> call, @NonNull Response<List<User>> response) {
                if (!isAdded()) return;
                endLoading();
                if (!response.isSuccessful() || response.body() == null || response.body().isEmpty()) {
                    return;
                }
                Set<Long> userIds = new HashSet<>();
                for (User u : response.body()) {
                    if (u != null && u.getId() != null) {
                        userIds.add(u.getId());
                    }
                }
                if (userIds.isEmpty()) return;

                Map<Long, MedicalHistory> merged = new LinkedHashMap<>();
                for (MedicalHistory local : MedicalHistoryRepository.getInstance().getMedicalHistoriesByUser(null)) {
                    if (local != null && local.getId() != null) {
                        merged.put(local.getId(), local);
                    }
                }

                AtomicInteger remaining = new AtomicInteger(userIds.size());
                beginLoading();
                for (Long uid : userIds) {
                    appointmentMedicalApi.getMedicalHistoriesByUser(uid).enqueue(new Callback<List<MedicalHistory>>() {
                        @Override
                        public void onResponse(@NonNull Call<List<MedicalHistory>> call, @NonNull Response<List<MedicalHistory>> resp) {
                            if (!isAdded()) return;
                            if (resp.isSuccessful() && resp.body() != null) {
                                MedicalHistoryRepository.getInstance().setHistoriesForUser(uid, resp.body());
                                synchronized (merged) {
                                    for (MedicalHistory h : resp.body()) {
                                        if (h != null && h.getId() != null) {
                                            merged.put(h.getId(), h);
                                        }
                                    }
                                }
                            }
                            if (remaining.decrementAndGet() == 0) {
                                endLoading();
                                filterAndRenderPaidMedical(new ArrayList<>(merged.values()));
                            }
                        }

                        @Override
                        public void onFailure(@NonNull Call<List<MedicalHistory>> call, @NonNull Throwable t) {
                            if (!isAdded()) return;
                            if (remaining.decrementAndGet() == 0) {
                                endLoading();
                                filterAndRenderPaidMedical(new ArrayList<>(merged.values()));
                            }
                        }
                    });
                }
            }

            @Override
            public void onFailure(@NonNull Call<List<User>> call, @NonNull Throwable t) {
                if (!isAdded()) return;
                endLoading();
            }
        });
    }

    private void filterAndRenderPaidMedical(List<MedicalHistory> source) {
        if (!isAdded() || rvMedical == null) return;
        paidMedicalHistories.clear();
        BigDecimal totalPaid = BigDecimal.ZERO;

        if (source != null) {
            for (MedicalHistory h : source) {
                if (h == null) continue;
                String st = h.getPaymentStatus() != null ? h.getPaymentStatus().trim().toUpperCase(Locale.US) : "";
                if ("PAID".equals(st)) {
                    if ((h.getPetName() == null || h.getPetName().trim().isEmpty()) && h.getPetId() != null) {
                        String mapped = petNameMap.get(h.getPetId());
                        if (mapped != null) h.setPetName(mapped);
                    }
                    paidMedicalHistories.add(h);
                    if (h.getCost() != null) {
                        totalPaid = totalPaid.add(h.getCost());
                    }
                }
            }
        }

        tvMedicalCount.setText(paidMedicalHistories.size() + " hồ sơ");
        tvMedicalTotalPaid.setText("Tổng đã thanh toán: " + CurrencyUtils.formatVND(totalPaid));

        if (paidMedicalHistories.isEmpty()) {
            tvMedicalEmpty.setVisibility(View.VISIBLE);
            rvMedical.setVisibility(View.GONE);
        } else {
            tvMedicalEmpty.setVisibility(View.GONE);
            rvMedical.setVisibility(View.VISIBLE);
            medicalAdapter.updateData(paidMedicalHistories);
        }
    }

    // ==================== TIỆN ÍCH HIỂN THỊ ====================

    private TextView buildDetailLine(String text, int colorRes) {
        TextView tv = new TextView(requireContext());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(4);
        tv.setLayoutParams(params);
        tv.setText(text);
        tv.setTextSize(13f);
        tv.setTextColor(ContextCompat.getColor(requireContext(), colorRes));
        return tv;
    }

    private String resolveImageUrl(String raw) {
        if (raw.startsWith("http://") || raw.startsWith("https://")) {
            return raw;
        }
        String root = RetrofitClient.BASE_URL.replaceFirst("/api/?$", "").replaceAll("/$", "");
        return root + (raw.startsWith("/") ? raw : "/" + raw);
    }

    private void showZoomImageDialog(String title, String imageUrl) {
        if (!isAdded()) return;
        Context ctx = requireContext();
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(16), dp(16), dp(16), dp(16));

        ImageView iv = new ImageView(ctx);
        iv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(340)));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Glide.with(ctx).load(imageUrl).into(iv);
        box.addView(iv);

        new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(box)
                .setPositiveButton("Đóng", null)
                .show();
    }

    private String safeText(@Nullable String val) {
        return val != null && !val.trim().isEmpty() ? val.trim() : "Chưa cập nhật";
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
