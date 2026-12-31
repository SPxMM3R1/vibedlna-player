package cl.streambox.tv;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

final class AppUpdater {
    static final int UNKNOWN_SOURCES_REQUEST = 1002;
    private static final String TAG = "VibeDlnaUpdate";
    /** Tiempo mínimo que «Comprobando» queda a la vista si la verificación es muy rápida. */
    private static final long VERIFY_VISIBLE_MS = 350L;
    /** Tope de espera del hilo de descarga a que el hilo principal pinte el estado «Comprobando». */
    private static final long VERIFY_STATE_BARRIER_MS = 1_500L;

    private final Activity activity;
    private final ExecutorService executor;
    private final Handler mainHandler;
    private final UpdateRepository repository = new UpdateRepository();
    private final UpdateCheckState checkState = new UpdateCheckState();

    private Dialog updateDialog;
    private UpdateInfo availableUpdate;
    private File pendingApk;
    private String deferredDialogMessage;
    private boolean downloading;
    private boolean installRequested;
    private boolean awaitingUnknownSources;
    private boolean hostResumed;
    private boolean destroyed;

    AppUpdater(Activity activity, ExecutorService executor, Handler mainHandler) {
        this.activity = activity;
        this.executor = executor;
        this.mainHandler = mainHandler;
    }

    /**
     * Busca actualizaciones. El chequeo automático (una vez, al arrancar) es silencioso; el manual
     * avisa con un Toast si no hay novedades o si falla. Todo el estado vive en el hilo principal.
     */
    void checkForUpdates(boolean manual) {
        if (destroyed || downloading) return;
        if (manual && pendingApk != null && pendingApk.isFile() && availableUpdate != null) {
            // El instalador se canceló con el APK ya descargado y verificado: se reabre el
            // diálogo para reintentar la instalación sin volver a consultar GitHub.
            if (canPresentDialog()) {
                checkState.clearDeferredOffer();
                showUpdateDialog(availableUpdate, null);
            } else {
                checkState.deferOffer();
            }
            return;
        }
        if (!checkState.begin(manual)) return;
        executor.submit(() -> {
            UpdateInfo found = null;
            Exception failure = null;
            try {
                found = repository.findAvailableUpdate(currentVersionName());
            } catch (Exception error) {
                failure = error;
            }
            UpdateInfo update = found;
            Exception error = failure;
            mainHandler.post(() -> onCheckFinished(update, error));
        });
    }

    /** Resultado de la consulta, ya en el hilo principal. */
    private void onCheckFinished(UpdateInfo update, Exception error) {
        if (destroyed) return;
        boolean manualFeedback = checkState.finish();
        if (update != null) {
            availableUpdate = update;
            if (canPresentDialog() && !downloading) {
                checkState.clearDeferredOffer();
                showUpdateDialog(update, null);
            } else {
                checkState.deferOffer();
            }
            return;
        }
        if (!manualFeedback) return;
        if (error != null) {
            Log.w(TAG, "No se pudo buscar actualizaciones", error);
            if (canUseActivity()) {
                Toast.makeText(activity,
                        "No se pudo buscar actualizaciones. Comprueba la conexión a Internet.",
                        Toast.LENGTH_SHORT).show();
            }
        } else if (canUseActivity()) {
            Toast.makeText(activity,
                    activity.getString(R.string.update_up_to_date, currentVersionName()),
                    Toast.LENGTH_LONG).show();
        }
    }

    boolean onActivityResult(int requestCode) {
        if (requestCode != UNKNOWN_SOURCES_REQUEST) return false;
        awaitingUnknownSources = false;
        if (pendingApk == null || !pendingApk.isFile()) return true;

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || activity.getPackageManager().canRequestPackageInstalls()) {
            launchInstaller(pendingApk);
        } else if (availableUpdate != null) {
            installRequested = false;
            deferredDialogMessage = activity.getString(R.string.update_permission_required);
        }
        return true;
    }

    void onHostResume() {
        hostResumed = true;
        if (awaitingUnknownSources && pendingApk != null && pendingApk.isFile()) {
            awaitingUnknownSources = false;
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                    || activity.getPackageManager().canRequestPackageInstalls()) {
                launchInstaller(pendingApk);
                return;
            }
            installRequested = false;
            deferredDialogMessage =
                    activity.getString(R.string.update_permission_required);
        }

        if (installRequested && pendingApk != null && pendingApk.isFile()) {
            requestInstallPermissionOrLaunch();
            return;
        }

        if (availableUpdate == null) {
            checkState.clearDeferredOffer();
            return;
        }
        if (deferredDialogMessage != null) {
            String message = deferredDialogMessage;
            deferredDialogMessage = null;
            checkState.clearDeferredOffer();
            showUpdateDialog(availableUpdate, message);
            return;
        }
        if (pendingApk != null) {
            // Con el APK descargado y el instalador cancelado, el diálogo solo se reabre a mano.
            checkState.clearDeferredOffer();
            return;
        }
        if (updateDialog == null && !downloading && checkState.takeDeferredOffer()) {
            showUpdateDialog(availableUpdate, null);
        }
    }

    void onHostPause() {
        hostResumed = false;
    }

    void destroy() {
        destroyed = true;
        if (updateDialog != null) {
            updateDialog.dismiss();
            updateDialog = null;
        }
    }

    // ---------------------------------------------------------------- diálogo y fases

    private void showUpdateDialog(UpdateInfo update, String statusMessage) {
        if (!canPresentDialog() || downloading) return;
        availableUpdate = update;
        if (updateDialog != null) updateDialog.dismiss();

        Dialog dialog = new Dialog(activity);
        updateDialog = dialog;
        View content = OptionsScreen.inflateDialogContent(activity, dialog, R.layout.dialog_update);
        UpdateUi ui = new UpdateUi(dialog, content);
        applyDialogTypefaces(ui);
        populateNotes(ui);
        ui.version.setText(update.getVersionName() == null ? "" : update.getVersionName());

        dialog.setCanceledOnTouchOutside(false);
        ui.laterButton.setOnClickListener(view -> dialog.dismiss());
        ui.installButton.setOnClickListener(view -> {
            if (pendingApk != null && pendingApk.isFile()) {
                installRequested = true;
                dialog.dismiss();
                requestInstallPermissionOrLaunch();
            } else {
                downloadAndInstall(ui, update);
            }
        });

        UpdatePresentation.Phase initialPhase;
        String initialDescription;
        if (statusMessage != null) {
            // Avisos de permiso o de instalador: el estado de error explica qué pasó y enfoca
            // «Reintentar»; el APK ya descargado y verificado se conserva para reintentar.
            initialPhase = UpdatePresentation.Phase.ERROR;
            initialDescription = statusMessage;
        } else {
            initialPhase = UpdatePresentation.Phase.AVAILABLE;
            initialDescription = UpdatePresentation.description(
                    initialPhase, currentVersionName());
        }
        renderPhase(ui, initialPhase, initialDescription);

        dialog.setOnShowListener(ignored -> {
            OptionsScreen.sizeDialogWindow(activity, dialog, 0.68f);
            if (UpdatePresentation.initialFocus(ui.phase)
                    == UpdatePresentation.FocusTarget.INSTALL
                    && ui.installButton.isEnabled()) {
                ui.installButton.requestFocus();
            }
        });
        dialog.setOnDismissListener(ignored -> {
            if (updateDialog == dialog) updateDialog = null;
            stopPulse(ui);
            checkState.clearDeferredOffer();
        });

        OptionsScreen.sizeDialogWindow(activity, dialog, 0.68f);
        dialog.show();
        OptionsScreen.sizeDialogWindow(activity, dialog, 0.68f);
    }

    private void applyDialogTypefaces(UpdateUi ui) {
        ui.title.setTypeface(TvUi.sans(activity, TvUi.W_EXTRABOLD));
        ui.overline.setTypeface(TvUi.mono(activity, TvUi.W_SEMIBOLD));
        ui.version.setTypeface(TvUi.mono(activity, TvUi.W_SEMIBOLD));
        ui.message.setTypeface(TvUi.sans(activity, TvUi.W_REGULAR));
        ui.progressLeft.setTypeface(TvUi.mono(activity, TvUi.W_REGULAR));
        ui.progressRight.setTypeface(TvUi.mono(activity, TvUi.W_REGULAR));
        ui.foot.setTypeface(TvUi.mono(activity, TvUi.W_REGULAR));
        ui.laterButton.setTypeface(TvUi.sans(activity, TvUi.W_BOLD));
        ui.installButton.setTypeface(TvUi.sans(activity, TvUi.W_BOLD));
        ui.laterButton.setBackground(TvUi.buttonBackground(
                activity, TvUi.BUTTON_SECONDARY));
        ui.laterButton.setTextColor(TvUi.buttonTextColor(TvUi.BUTTON_SECONDARY));
        ui.installButton.setBackground(TvUi.buttonBackground(
                activity, TvUi.BUTTON_PRIMARY));
        ui.installButton.setTextColor(TvUi.buttonTextColor(TvUi.BUTTON_PRIMARY));
        ui.laterButton.setText(UpdatePresentation.laterLabel());
    }

    /** Las notas de «disponible» explican la verificación; no inventan notas de versión. */
    private void populateNotes(UpdateUi ui) {
        for (String note : UpdatePresentation.availableNotes()) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            TextView bullet = TvUi.sans(activity, "•", 12.3f, TvUi.SIGNAL, TvUi.W_BOLD);
            bullet.setLineSpacing(0f, 1.2f);
            LinearLayout.LayoutParams bulletParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            bulletParams.rightMargin = dp(4f);
            row.addView(bullet, bulletParams);
            TextView text = TvUi.sans(activity, note, 12.3f, TvUi.INK_2, TvUi.W_REGULAR);
            text.setLineSpacing(0f, 1.2f);
            row.addView(text, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(4f);
            ui.notesList.addView(row, rowParams);
        }
    }

    private void renderPhase(UpdateUi ui, UpdatePresentation.Phase phase, String description) {
        ui.phase = phase;
        String overline = UpdatePresentation.overline(phase);
        boolean error = phase == UpdatePresentation.Phase.ERROR;
        ui.overline.setText(overline);
        ui.overline.setTextColor(error ? TvUi.DANGER : TvUi.SIGNAL_HI);
        ui.message.setText(description == null ? "" : description);
        ui.notes.setVisibility(UpdatePresentation.notesVisible(phase) ? View.VISIBLE : View.GONE);
        boolean progressVisible = UpdatePresentation.isProgress(phase);
        ui.progressBlock.setVisibility(progressVisible ? View.VISIBLE : View.GONE);

        boolean enabled = UpdatePresentation.actionsEnabled(phase);
        ui.laterButton.setEnabled(enabled);
        ui.installButton.setEnabled(enabled);
        float alpha = enabled ? 1f : 0.42f;
        ui.laterButton.setAlpha(alpha);
        ui.installButton.setAlpha(alpha);
        ui.installButton.setText(UpdatePresentation.installLabel(phase));
        ui.foot.setText(UpdatePresentation.foot(phase));

        if (error) {
            ui.icon.setImageResource(R.drawable.dialog_ic_warning);
            ui.icon.setColorFilter(TvUi.DANGER);
            ui.iconFrame.setBackgroundResource(R.drawable.dialog_icon_frame_danger);
        } else if (phase == UpdatePresentation.Phase.VERIFYING) {
            ui.icon.setImageResource(R.drawable.dialog_ic_shield);
            ui.icon.setColorFilter(TvUi.INK_2);
            ui.iconFrame.setBackgroundResource(R.drawable.dialog_icon_frame);
        } else {
            ui.icon.setImageResource(R.drawable.dialog_ic_download);
            ui.icon.setColorFilter(TvUi.INK_2);
            ui.iconFrame.setBackgroundResource(R.drawable.dialog_icon_frame);
        }

        if (phase == UpdatePresentation.Phase.DOWNLOADING) {
            ui.percent = 0;
            ui.percentKnown = false;
            renderDownloadProgress(ui);
        } else if (phase == UpdatePresentation.Phase.VERIFYING) {
            stopPulse(ui);
            ui.progress.setProgress(100);
            ui.progressLeft.setText(UpdatePresentation.verifyingLeft());
            ui.progressRight.setText(UpdatePresentation.verifyingRight());
            ui.progress.setContentDescription(overline + ". "
                    + UpdatePresentation.verifyingLeft());
            startPulse(ui);
        } else {
            stopPulse(ui);
            ui.progress.setProgress(0);
        }

        if (dialogIsShowing(ui)
                && enabled
                && UpdatePresentation.initialFocus(phase) == UpdatePresentation.FocusTarget.INSTALL) {
            ui.installButton.requestFocus();
        }
    }

    private boolean dialogIsShowing(UpdateUi ui) {
        return updateDialog == ui.dialog && ui.dialog.isShowing();
    }

    private void renderDownloadProgress(UpdateUi ui) {
        int percent = UpdatePresentation.clampPercent(ui.percent);
        boolean totalKnown = ui.totalBytes > 0L;
        boolean showValue = totalKnown || ui.percentKnown;
        if (showValue) {
            stopPulse(ui);
            ui.progress.setProgress(percent);
            ui.progressLeft.setText(totalKnown
                    ? UpdatePresentation.downloadMeta(
                    ui.totalBytes * percent / 100L, ui.totalBytes)
                    : UpdatePresentation.downloadingUnknownSize());
            ui.progressRight.setText(UpdatePresentation.percentLabel(percent));
        } else {
            ui.progress.setProgress(100);
            ui.progressLeft.setText(UpdatePresentation.downloadingUnknownSize());
            ui.progressRight.setText("");
            startPulse(ui);
        }
        ui.progress.setContentDescription(
                UpdatePresentation.overline(UpdatePresentation.Phase.DOWNLOADING)
                        + ", " + UpdatePresentation.percentLabel(percent));
    }

    /**
     * Descarga el APK y lo verifica. La verificación sigue siendo {@link #verifyDownloadedApk}
     * en el hilo de trabajo; el estado «Comprobando» se pinta en el hilo principal antes de
     * llamarla y se sostiene brevemente para que sea visible incluso si la verificación es rápida.
     */
    private void downloadAndInstall(UpdateUi ui, UpdateInfo update) {
        if (downloading) return;
        downloading = true;
        installRequested = true;
        ui.totalBytes = update.getSizeBytes();
        ui.percent = 0;
        ui.percentKnown = false;
        final String currentVersion = currentVersionName();
        renderPhase(ui, UpdatePresentation.Phase.DOWNLOADING,
                UpdatePresentation.description(UpdatePresentation.Phase.DOWNLOADING, currentVersion));

        executor.submit(() -> {
            File apk;
            try {
                apk = repository.download(update, activity.getCacheDir(), percent ->
                        mainHandler.post(() -> {
                            if (destroyed || updateDialog != ui.dialog
                                    || ui.phase != UpdatePresentation.Phase.DOWNLOADING) {
                                return;
                            }
                            ui.percent = UpdatePresentation.clampPercent(percent);
                            ui.percentKnown = true;
                            renderDownloadProgress(ui);
                        }));
            } catch (Exception downloadError) {
                Log.w(TAG, "No se pudo descargar la actualización", downloadError);
                showDownloadFailure(ui, UpdatePresentation.Failure.DOWNLOAD,
                        shortMessage(downloadError));
                return;
            }

            // Pintar «Comprobando» en el hilo principal y esperar a que quede aplicado antes de
            // verificar. Si el diálogo ya no está, se verifica igualmente (la seguridad no cambia).
            CountDownLatch shown = new CountDownLatch(1);
            boolean[] rendered = {false};
            long[] shownAt = {0L};
            mainHandler.post(() -> {
                if (!destroyed && updateDialog == ui.dialog) {
                    renderPhase(ui, UpdatePresentation.Phase.VERIFYING,
                            UpdatePresentation.description(UpdatePresentation.Phase.VERIFYING,
                                    currentVersion));
                    rendered[0] = true;
                }
                shownAt[0] = SystemClock.uptimeMillis();
                shown.countDown();
            });
            try {
                shown.await(VERIFY_STATE_BARRIER_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }

            try {
                verifyDownloadedApk(apk);
            } catch (Exception verifyError) {
                Log.w(TAG, "No se pudo verificar la actualización descargada", verifyError);
                showDownloadFailure(ui, UpdatePresentation.Failure.VERIFY,
                        shortMessage(verifyError));
                return;
            }

            holdVerifyingVisible(rendered[0], shownAt[0]);

            mainHandler.post(() -> {
                downloading = false;
                pendingApk = apk;
                if (!canUseActivity()) return;
                if (updateDialog != null) updateDialog.dismiss();
                if (hostResumed) requestInstallPermissionOrLaunch();
            });
        });
    }

    private void showDownloadFailure(UpdateUi ui, UpdatePresentation.Failure failure,
                                     String detail) {
        String description = UpdatePresentation.errorDescription(failure, detail);
        mainHandler.post(() -> {
            downloading = false;
            installRequested = false;
            if (!canUseActivity()) return;
            if (updateDialog != ui.dialog) return;
            renderPhase(ui, UpdatePresentation.Phase.ERROR, description);
        });
    }

    private void holdVerifyingVisible(boolean rendered, long shownAt) {
        if (!rendered || shownAt <= 0L) return;
        long elapsed = SystemClock.uptimeMillis() - shownAt;
        if (elapsed >= VERIFY_VISIBLE_MS) return;
        try {
            Thread.sleep(VERIFY_VISIBLE_MS - elapsed);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** Pulso de 1,3 s (ida y vuelta) de la barra mientras se comprueba el paquete y la firma. */
    private void startPulse(UpdateUi ui) {
        if (ui.pulse != null) return;
        if (TvUi.reduceMotion(activity)) {
            ui.progress.setAlpha(0.58f);
            return;
        }
        ObjectAnimator animator = ObjectAnimator.ofFloat(ui.progress, View.ALPHA, 1f, 0.58f);
        animator.setDuration(650L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.start();
        ui.pulse = animator;
    }

    private void stopPulse(UpdateUi ui) {
        if (ui.pulse != null) {
            ui.pulse.cancel();
            ui.pulse = null;
        }
        ui.progress.setAlpha(1f);
    }

    // ---------------------------------------------------------------- permiso e instalación

    private void requestInstallPermissionOrLaunch() {
        if (pendingApk == null || !pendingApk.isFile()) return;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                || activity.getPackageManager().canRequestPackageInstalls()) {
            launchInstaller(pendingApk);
            return;
        }

        Intent settingsIntent = new Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + activity.getPackageName())
        );
        if (settingsIntent.resolveActivity(activity.getPackageManager()) == null) {
            installRequested = false;
            if (availableUpdate != null) {
                String message = activity.getString(R.string.update_permission_unavailable);
                if (canPresentDialog()) {
                    showUpdateDialog(availableUpdate, message);
                } else {
                    deferredDialogMessage = message;
                }
            }
            return;
        }
        awaitingUnknownSources = true;
        activity.startActivityForResult(settingsIntent, UNKNOWN_SOURCES_REQUEST);
    }

    private void launchInstaller(File apk) {
        try {
            Uri contentUri = FileProvider.getUriForFile(
                    activity,
                    activity.getPackageName() + ".fileprovider",
                    apk
            );
            Intent installIntent = new Intent(Intent.ACTION_INSTALL_PACKAGE);
            installIntent.setData(contentUri);
            installIntent.setClipData(ClipData.newRawUri("VibeDLNA Player", contentUri));
            installIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (installIntent.resolveActivity(activity.getPackageManager()) == null) {
                throw new IllegalStateException("No hay un instalador de APK disponible.");
            }
            installRequested = false;
            activity.startActivity(installIntent);
        } catch (Exception error) {
            installRequested = false;
            Log.w(TAG, "No se pudo iniciar el instalador de Android", error);
            if (availableUpdate != null && canUseActivity()) {
                String message = UpdatePresentation.errorDescription(
                        UpdatePresentation.Failure.INSTALL, shortMessage(error));
                if (canPresentDialog()) {
                    showUpdateDialog(availableUpdate, message);
                } else {
                    deferredDialogMessage = message;
                }
            }
        }
    }

    // ---------------------------------------------------------------- verificación (autoridad)

    private void verifyDownloadedApk(File apk) throws Exception {
        PackageManager packageManager = activity.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;

        PackageInfo candidate = packageManager.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        PackageInfo installed = packageManager.getPackageInfo(activity.getPackageName(), flags);
        if (candidate == null || !activity.getPackageName().equals(candidate.packageName)) {
            throw new SecurityException("El APK no pertenece a VibeDLNA Player.");
        }

        long candidateVersion = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? candidate.getLongVersionCode()
                : candidate.versionCode;
        long installedVersion = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                ? installed.getLongVersionCode()
                : installed.versionCode;
        if (candidateVersion <= installedVersion) {
            throw new SecurityException("El APK no es una versión más reciente.");
        }

        Set<String> installedSigners = signerDigests(installed);
        Set<String> candidateSigners = signerDigests(candidate);
        if (installedSigners.isEmpty() || !installedSigners.equals(candidateSigners)) {
            throw new SecurityException("La firma del APK no coincide con la instalación.");
        }
    }

    private static Set<String> signerDigests(PackageInfo packageInfo) throws Exception {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (packageInfo.signingInfo == null) return new HashSet<>();
            signatures = packageInfo.signingInfo.getApkContentsSigners();
        } else {
            signatures = packageInfo.signatures;
        }

        Set<String> result = new HashSet<>();
        if (signatures == null) return result;
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        for (Signature signature : signatures) {
            result.add(toHex(digest.digest(signature.toByteArray())));
        }
        return result;
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) result.append(String.format("%02x", value & 0xff));
        return result.toString();
    }

    // ---------------------------------------------------------------- utilidades

    private boolean canUseActivity() {
        return !destroyed && !activity.isFinishing()
                && (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR1
                || !activity.isDestroyed());
    }

    private String currentVersionName() {
        try {
            String versionName = activity.getPackageManager()
                    .getPackageInfo(activity.getPackageName(), 0)
                    .versionName;
            return versionName == null ? "0.0.0" : versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            return "0.0.0";
        }
    }

    private boolean canPresentDialog() {
        return hostResumed && canUseActivity();
    }

    private int dp(float value) {
        return TvUi.dp(activity, value);
    }

    private static String shortMessage(Throwable error) {
        String message = error == null ? null : error.getMessage();
        return message == null || message.trim().isEmpty() ? "Error desconocido." : message;
    }

    /** Referencias vivas de un diálogo de actualización concreto. */
    private final class UpdateUi {
        final Dialog dialog;
        final TextView title;
        final TextView overline;
        final TextView version;
        final TextView message;
        final View notes;
        final LinearLayout notesList;
        final View progressBlock;
        final ProgressBar progress;
        final TextView progressLeft;
        final TextView progressRight;
        final Button laterButton;
        final Button installButton;
        final TextView foot;
        final ImageView icon;
        final View iconFrame;
        UpdatePresentation.Phase phase = UpdatePresentation.Phase.AVAILABLE;
        ObjectAnimator pulse;
        long totalBytes;
        int percent;
        boolean percentKnown;

        UpdateUi(Dialog dialog, View content) {
            this.dialog = dialog;
            title = content.findViewById(R.id.update_title);
            overline = content.findViewById(R.id.update_overline);
            version = content.findViewById(R.id.update_version);
            message = content.findViewById(R.id.update_message);
            notes = content.findViewById(R.id.update_notes);
            notesList = content.findViewById(R.id.update_notes_list);
            progressBlock = content.findViewById(R.id.update_progress_block);
            progress = content.findViewById(R.id.update_progress);
            progressLeft = content.findViewById(R.id.update_progress_left);
            progressRight = content.findViewById(R.id.update_progress_right);
            laterButton = content.findViewById(R.id.update_later_button);
            installButton = content.findViewById(R.id.update_install_button);
            foot = content.findViewById(R.id.update_foot);
            icon = content.findViewById(R.id.update_icon);
            iconFrame = content.findViewById(R.id.update_icon_frame);
        }
    }
}
