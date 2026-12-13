package id.fuff.authenticator;

import android.app.Dialog;
import android.graphics.*;
import android.hardware.Camera;
import android.view.*;
import android.widget.*;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import static id.fuff.authenticator.FuffUi.*;

/** Only one frame is decoded at a time, away from the UI thread. No frames are retained. */
@SuppressWarnings("deprecation")
final class Scanner extends Dialog implements SurfaceHolder.Callback {
    private final MainActivity host;
    private final FuffUi ui;
    private final Consumer<String> result;
    private final Runnable unavailable;
    private final ImageButton light;
    private final SurfaceView preview;
    private Camera camera;
    private boolean torch;

    Scanner(MainActivity host, FuffUi ui, Consumer<String> result, Runnable unavailable) {
        super(host, android.R.style.Theme_Material_NoActionBar);
        this.host = host;
        this.ui = ui;
        this.result = result;
        this.unavailable = unavailable;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        FrameLayout screen = new FrameLayout(host);
        screen.setBackgroundColor(BLACK);
        preview = new SurfaceView(host);
        preview.getHolder().addCallback(this);
        preview.setContentDescription("Einrichtungs-QR-Code vor die Kamera halten");
        screen.addView(preview, full());
        screen.addView(new View(host) {
            private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF target = new RectF();
            private final Path mask = new Path();
            @Override protected void onDraw(Canvas c) {
                float side = Math.min(getWidth() * .76f, getHeight() * .54f);
                float left = (getWidth() - side) / 2f, top = (getHeight() - side) / 2f;
                target.set(left, top, left + side, top + side);
                mask.reset();
                mask.addRoundRect(target, ui.dp(22), ui.dp(22), Path.Direction.CW);
                c.save();
                c.clipOutPath(mask);
                c.drawColor(0x9a030305);
                c.restore();
                brush.setColor(MINT);
                brush.setStrokeWidth(ui.dp(2));
                brush.setStyle(Paint.Style.STROKE);
                c.drawPath(mask, brush);
            }
        }, full());
        LinearLayout bar = ui.row();
        ui.pad(bar, 16, 16, 16, 16);
        bar.addView(ui.iconButton("Schließen", R.drawable.ic_x, SURFACE, WHITE, this::dismiss), ui.dp(48), ui.dp(48));
        bar.addView(ui.center("QR-Code scannen", 19, WHITE, 680), weight());
        light = ui.iconButton("Licht einschalten", R.drawable.ic_flashlight, SURFACE, WHITE, this::toggleLight);
        light.setVisibility(View.INVISIBLE);
        bar.addView(light, ui.dp(48), ui.dp(48));
        screen.addView(bar, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP));
        Button key = ui.action("Schlüssel eingeben", 0, true, () -> {
            dismiss();
            host.manualCode();
        });
        FrameLayout.LayoutParams action = new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM);
        action.setMargins(ui.dp(22), 0, ui.dp(22), ui.dp(20));
        screen.addView(key, action);
        setContentView(screen);
    }

    private void toggleLight() {
        if (camera == null) return;
        try {
            Camera.Parameters parameters = camera.getParameters();
            parameters.setFlashMode(torch ? Camera.Parameters.FLASH_MODE_OFF : Camera.Parameters.FLASH_MODE_TORCH);
            camera.setParameters(parameters);
            torch = !torch;
            light.setContentDescription(torch ? "Licht ausschalten" : "Licht einschalten");
            light.setImageDrawable(ui.glyph(torch ? R.drawable.ic_flashlight_off : R.drawable.ic_flashlight,
                    torch ? MINT : WHITE, 22));
        } catch (RuntimeException error) {
            light.setVisibility(View.INVISIBLE);
        }
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        try {
            Camera.CameraInfo info = new Camera.CameraInfo();
            int id = 0;
            for (int i = 0; i < Camera.getNumberOfCameras(); i++) {
                Camera.getCameraInfo(i, info);
                id = i;
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) break;
            }
            camera = Camera.open(id);
            Camera.Parameters parameters = camera.getParameters();
            List<String> modes = parameters.getSupportedFocusModes();
            if (modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                parameters.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            List<String> flash = parameters.getSupportedFlashModes();
            if (flash != null && flash.contains(Camera.Parameters.FLASH_MODE_TORCH)) light.setVisibility(View.VISIBLE);
            Camera.Size selected = null;
            for (Camera.Size size : parameters.getSupportedPreviewSizes()) {
                if (size.width <= 1600 && size.height <= 1200 &&
                        (selected == null || size.width * size.height > selected.width * selected.height)) selected = size;
            }
            if (selected != null) parameters.setPreviewSize(selected.width, selected.height);
            camera.setParameters(parameters);
            int rotation = host.getDisplay().getRotation() * 90;
            int angle = info.facing == Camera.CameraInfo.CAMERA_FACING_BACK
                    ? (info.orientation - rotation + 360) % 360 : (360 - (info.orientation + rotation) % 360) % 360;
            camera.setDisplayOrientation(angle);
            camera.setPreviewDisplay(holder);
            Camera.Size size = camera.getParameters().getPreviewSize();
            int width = angle % 180 == 0 ? size.width : size.height;
            int height = angle % 180 == 0 ? size.height : size.width;
            float scale = Math.max(preview.getWidth() / (float)width, preview.getHeight() / (float)height);
            if (scale > 0) preview.setLayoutParams(new FrameLayout.LayoutParams(Math.round(width * scale),
                    Math.round(height * scale), Gravity.CENTER));
            camera.startPreview();
            request(camera, size);
        } catch (IOException | RuntimeException error) {
            dismiss();
            unavailable.run();
        }
    }

    private void request(Camera source, Camera.Size size) {
        if (camera != source) return;
        try {
            camera.setOneShotPreviewCallback((data, current) -> host.runWorker(() -> {
                String value = null;
                try {
                    PlanarYUVLuminanceSource image = new PlanarYUVLuminanceSource(
                            data, size.width, size.height, 0, 0, size.width, size.height, false);
                    value = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(image))).getText();
                } catch (ReaderException | RuntimeException ignored) {
                    // A frame without a readable QR code is normal.
                }
                String payload = value;
                host.runOnUiThread(() -> {
                    if (camera != source || !isShowing()) return;
                    if (payload == null) request(source, size);
                    else {
                        dismiss();
                        result.accept(payload);
                    }
                });
            }));
        } catch (RuntimeException error) {
            dismiss();
            unavailable.run();
        }
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
    @Override public void surfaceDestroyed(SurfaceHolder holder) { release(); }

    @Override public void dismiss() {
        release();
        super.dismiss();
    }

    private void release() {
        Camera current = camera;
        camera = null;
        if (current != null) current.release();
    }
}
