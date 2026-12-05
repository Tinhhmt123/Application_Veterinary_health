package com.example.healthy_pet;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.fragment.app.Fragment;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CircleCrop;
import com.example.healthy_pet.repository.AppointmentRepository;
import com.example.healthy_pet.repository.MedicalHistoryRepository;
import com.example.healthy_pet.ui.Page_Admin;
import com.example.healthy_pet.ui.Page_User;
import com.example.healthy_pet.ui.ai.AiPetFragment;
import com.example.healthy_pet.ui.auth.Login_Admin_User;
import com.example.healthy_pet.ui.history.HistoryHubFragment;
import com.example.healthy_pet.ui.vaccine.VaccineAlertFragment;
import com.example.healthy_pet.utils.SessionManager;
import com.google.android.material.switchmaterial.SwitchMaterial;

/**
 * Activity gốc của Healthy Pet.
 * Quản lý DrawerLayout chuẩn Google Stitch, trạng thái Light/Dark Mode và điều hướng trang gốc.
 */
public class MainActivity extends AppCompatActivity {

    private DrawerLayout drawerLayout;
    private SessionManager sessionManager;
    private boolean isAdminMode;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        sessionManager = new SessionManager(this);
        AppointmentRepository.getInstance().initContext(this);
        MedicalHistoryRepository.getInstance().initContext(this);
        AppCompatDelegate.setDefaultNightMode(
                sessionManager.isDarkMode()
                        ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO
        );

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        drawerLayout = findViewById(R.id.drawerLayout);
        if (drawerLayout == null || findViewById(R.id.fragmentContainer) == null) {
            Toast.makeText(this,
                    "activity_main.xml thiếu drawerLayout hoặc fragmentContainer.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        setupDrawerSettings();
        setupDrawerCloseButton();
        setupLogoutButton();
        setupDrawerNavigationItems();
        setupAiChatButton();
        syncDrawerUserHeader();

        if (savedInstanceState == null) {
            if (sessionManager.isLoggedIn()) {
                openRolePage(sessionManager.getRole());
            } else {
                openLoginPage();
            }
        }
    }

    /** Được Login_Admin_User gọi sau khi đăng nhập thành công. */
    public void openRolePage(@Nullable String role) {
        isAdminMode = "ADMIN".equalsIgnoreCase(role);
        syncDrawerUserHeader();

        if (drawerLayout != null) {
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_UNLOCKED);
            drawerLayout.closeDrawer(GravityCompat.START);
        }

        Fragment page = isAdminMode ? new Page_Admin() : new Page_User();
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, page)
                .commit();
    }

    /** Được AccountFragment gọi sau khi đăng xuất hoặc khi phiên không còn hợp lệ. */
    public void openLoginPage() {
        if (drawerLayout != null) {
            drawerLayout.closeDrawer(GravityCompat.START);
            drawerLayout.setDrawerLockMode(DrawerLayout.LOCK_MODE_LOCKED_CLOSED);
        }
        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, new Login_Admin_User())
                .commit();
    }

    /** Được Page_User và Page_Admin gọi khi người dùng chạm nút mở menu. */
    public void openDrawer() {
        if (drawerLayout != null
                && sessionManager != null
                && sessionManager.isLoggedIn()) {
            drawerLayout.openDrawer(GravityCompat.START);
        }
    }

    /** Đồng bộ tên, email, vai trò, màu nền header và ảnh đại diện trong Drawer. */
    public void syncDrawerUserHeader() {
        if (sessionManager == null) return;

        View headerLayout = findViewById(R.id.layoutDrawerHeader);
        TextView tvName = findViewById(R.id.tvDrawerUserName);
        TextView tvEmail = findViewById(R.id.tvDrawerUserEmail);
        TextView tvRoleBadge = findViewById(R.id.tvDrawerUserRoleBadge);
        ImageView ivAvatar = findViewById(R.id.ivDrawerUserAvatar);

        String fullName = sessionManager.getFullName();
        String email = sessionManager.getEmail();
        String role = sessionManager.getRole();
        isAdminMode = "ADMIN".equalsIgnoreCase(role);

        if (headerLayout != null) {
            headerLayout.setBackgroundColor(ContextCompat.getColor(
                    this, isAdminMode ? R.color.stitch_header_admin : R.color.stitch_header_user));
        }

        if (tvName != null) {
            tvName.setText(fullName == null || fullName.trim().isEmpty()
                    ? "Healthy Pet" : fullName);
        }
        if (tvEmail != null) {
            tvEmail.setText(email == null || email.trim().isEmpty()
                    ? "Chăm sóc thú cưng toàn diện" : email);
        }
        if (tvRoleBadge != null) {
            if (isAdminMode) {
                tvRoleBadge.setText("ADMIN");
                tvRoleBadge.setBackgroundResource(R.drawable.bg_badge_indigo);
                tvRoleBadge.setTextColor(ContextCompat.getColor(this, R.color.stitch_admin_badge_text));
            } else {
                tvRoleBadge.setText("Khách hàng");
                tvRoleBadge.setBackgroundResource(R.drawable.bg_stitch_pill_secondary);
                tvRoleBadge.setTextColor(ContextCompat.getColor(this, R.color.stitch_on_secondary_container));
            }
        }
        if (ivAvatar != null) {
            String avatarUrl = sessionManager.getAvatarUrl();
            if (avatarUrl != null && !avatarUrl.trim().isEmpty()) {
                Glide.with(this)
                        .load(avatarUrl)
                        .transform(new CircleCrop())
                        .placeholder(R.mipmap.ic_launcher_round)
                        .error(R.mipmap.ic_launcher_round)
                        .into(ivAvatar);
            } else {
                ivAvatar.setImageResource(R.mipmap.ic_launcher_round);
            }
        }
    }

    private void setupDrawerSettings() {
        SwitchMaterial switchDarkMode = findViewById(R.id.switchDarkMode);
        SwitchMaterial switchAlert7Days = findViewById(R.id.switchAlert7Days);
        TextView tvAiAnswerBox = findViewById(R.id.tvAiAnswerBox);

        if (switchDarkMode != null) {
            switchDarkMode.setOnCheckedChangeListener(null);
            switchDarkMode.setChecked(sessionManager.isDarkMode());
            switchDarkMode.setOnCheckedChangeListener((button, checked) -> {
                if (checked != sessionManager.isDarkMode()) {
                    sessionManager.setDarkMode(checked);
                    AppCompatDelegate.setDefaultNightMode(
                            checked ? AppCompatDelegate.MODE_NIGHT_YES
                                    : AppCompatDelegate.MODE_NIGHT_NO
                    );
                }
            });
        }

        if (switchAlert7Days != null) {
            switchAlert7Days.setOnCheckedChangeListener(null);
            switchAlert7Days.setChecked(sessionManager.isAlert7DaysEnabled());
            switchAlert7Days.setOnCheckedChangeListener((button, checked) -> {
                sessionManager.setAlert7DaysEnabled(checked);
                Fragment currentRoot = getSupportFragmentManager().findFragmentById(R.id.fragmentContainer);
                if (currentRoot instanceof Page_User) {
                    Fragment centerFrag = currentRoot.getChildFragmentManager().findFragmentById(R.id.userContentContainer);
                    if (centerFrag instanceof VaccineAlertFragment) {
                        ((VaccineAlertFragment) centerFrag).refreshHealthAlerts();
                    }
                }
                Toast.makeText(this,
                        checked ? "Đã bật cảnh báo tiêm chủng trước 7 ngày."
                                : "Đã tắt cảnh báo tiêm chủng trước 7 ngày.",
                        Toast.LENGTH_SHORT).show();
            });
        }

        View faq1 = findViewById(R.id.btnAiFaq1);
        if (faq1 != null && tvAiAnswerBox != null) {
            faq1.setOnClickListener(v -> tvAiAnswerBox.setText(
                    "AI Bác Sĩ Thú Y:\nNôn dịch vàng có thể liên quan đến dạ dày hoặc dịch mật. "
                            + "Hãy theo dõi bé và đưa bé đi khám nếu tình trạng kéo dài hoặc có dấu hiệu bất thường."));
        }

        View faq2 = findViewById(R.id.btnAiFaq2);
        if (faq2 != null && tvAiAnswerBox != null) {
            faq2.setOnClickListener(v -> tvAiAnswerBox.setText(
                    "AI Bác Sĩ Thú Y:\nLịch tiêm phụ thuộc vào tuổi, loại vaccine và sức khỏe của thú cưng. "
                            + "Bạn nên xác nhận lịch cụ thể với bác sĩ thú y."));
        }
    }

    private void setupDrawerNavigationItems() {
        View btnHistory = findViewById(R.id.btnDrawerHistory);
        if (btnHistory != null) {
            btnHistory.setOnClickListener(v -> {
                if (!sessionManager.isLoggedIn()) {
                    openLoginPage();
                    return;
                }
                drawerLayout.closeDrawer(GravityCompat.START);
                v.postDelayed(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    getSupportFragmentManager()
                            .beginTransaction()
                            .replace(R.id.fragmentContainer, HistoryHubFragment.newInstance(isAdminMode))
                            .addToBackStack("history_hub")
                            .commit();
                }, 180);
            });
        }
    }

    private void setupDrawerCloseButton() {
        View close = findViewById(R.id.btnCloseDrawer);
        if (close != null) {
            close.setOnClickListener(v -> drawerLayout.closeDrawer(GravityCompat.START));
        }
    }

    private void setupLogoutButton() {
        View logout = findViewById(R.id.btnDrawerLogout);
        if (logout != null) {
            logout.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
                    .setTitle("Đăng xuất")
                    .setMessage("Bạn có chắc chắn muốn đăng xuất không?")
                    .setNegativeButton("Hủy", null)
                    .setPositiveButton("Đăng xuất", (dialog, which) -> {
                        sessionManager.logout();
                        openLoginPage();
                    })
                    .show());
        }
    }

    @Override
    public void onBackPressed() {
        if (drawerLayout != null && drawerLayout.isDrawerOpen(GravityCompat.START)) {
            drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }
        super.onBackPressed();
    }

    private void setupAiChatButton() {
        View btnOpenAiChat = findViewById(R.id.btnOpenAiChat);
        if (btnOpenAiChat == null) return;

        btnOpenAiChat.setOnClickListener(v -> {
            if (!sessionManager.isLoggedIn()) {
                openLoginPage();
                return;
            }
            drawerLayout.closeDrawer(GravityCompat.START);
            v.postDelayed(() -> {
                if (isFinishing() || isDestroyed()) return;
                getSupportFragmentManager()
                        .beginTransaction()
                        .replace(R.id.fragmentContainer, new AiPetFragment(), "AI_PET_FRAGMENT")
                        .addToBackStack("ai_pet")
                        .commit();
            }, 200);
        });
    }
}
