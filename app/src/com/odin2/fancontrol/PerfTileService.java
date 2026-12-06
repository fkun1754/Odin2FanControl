package com.odin2.fancontrol;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PerfTileService extends TileService {

    private static final String[] CYCLE = { "default", "standard", "performance", "high" };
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
            String next = "standard";
            for (int i = 0; i < CYCLE.length; i++) {
                if (CYCLE[i].equals(st.perf)) {
                    next = CYCLE[(i + 1) % CYCLE.length];
                    break;
                }
            }
            FanController.setPerfMode(next);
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
        String sub = FanController.perfLabel(st.perf);
        int state = "default".equals(st.perf) ? Tile.STATE_INACTIVE : Tile.STATE_ACTIVE;
        updateTileUi(sub, state);
    }

    private void updateTileUi(String subtitle, int state) {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setLabel(getString(R.string.tile_perf_label));
        tile.setSubtitle(subtitle);
        tile.setState(state);
        tile.updateTile();
    }
}
