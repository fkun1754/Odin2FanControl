package com.odin2.fancontrol;

import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BypassTileService extends TileService {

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
            FanController.setBypass(!st.bypass);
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
        String sub = st.bypassActive ? ("已开启 · " + st.battMa + "mA") : ("已关闭 · " + st.battPct + "%");
        int state = st.bypassActive ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE;
        updateTileUi(sub, state);
    }

    private void updateTileUi(String subtitle, int state) {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setLabel(getString(R.string.tile_bypass_label));
        tile.setSubtitle(subtitle);
        tile.setState(state);
        tile.updateTile();
    }
}
