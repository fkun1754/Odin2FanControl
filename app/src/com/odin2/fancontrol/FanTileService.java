package com.odin2.fancontrol;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FanTileService extends TileService {

    private static final String[] CYCLE = { "off", "quiet", "smart", "sport" };
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    @Override
    public void onStartListening() {
        super.onStartListening();
        io.execute(() -> applyStatusToTile(FanController.getStatus()));
    }

    @Override
    public void onClick() {
        super.onClick();
        io.execute(() -> {
            FanController.Status st = FanController.getStatus();
            if (!st.rootOk) {
                updateTileUi("需授权 Root", Tile.STATE_UNAVAILABLE);
                return;
            }
            String next = "quiet";
            for (int i = 0; i < CYCLE.length; i++) {
                if (CYCLE[i].equals(st.mode)) {
                    next = CYCLE[(i + 1) % CYCLE.length];
                    break;
                }
            }
            FanController.setFanMode(next, st.manualPwm);
            applyStatusToTile(FanController.getStatus());
        });
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private void applyStatusToTile(FanController.Status st) {
        if (!st.rootOk) {
            updateTileUi("未授权", Tile.STATE_INACTIVE);
            return;
        }
        int pct = Math.round(st.pwm * 100f / 255f);
        String sub = FanController.modeLabel(st.mode) + " · " + pct + "%";
        int state = "off".equals(st.mode) ? Tile.STATE_INACTIVE : Tile.STATE_ACTIVE;
        updateTileUi(sub, state);
    }

    private void updateTileUi(String subtitle, int state) {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setLabel(getString(R.string.tile_fan_label));
        tile.setSubtitle(subtitle);
        tile.setState(state);
        tile.updateTile();
    }
}
