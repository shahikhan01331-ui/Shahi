package com.shahi.tilawat;

import android.app.DownloadManager;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private final ArrayList<String> titles = new ArrayList<>();
    private final ArrayList<String> urls = new ArrayList<>();
    private final ArrayList<Integer> paras = new ArrayList<>();

    private MediaPlayer mediaPlayer;
    private TextView txtNowPlaying, txtStatus;
    private SeekBar seekBar;
    private Button btnPlayPause, btnPrev, btnNext;
    private ListView listViewPara;
    private ArrayAdapter<String> adapter;

    private int currentIndex = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable updateSeekBar = new Runnable() {
        @Override
        public void run() {
            if (mediaPlayer != null && mediaPlayer.isPlaying()) {
                seekBar.setProgress(mediaPlayer.getCurrentPosition());
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        txtNowPlaying = findViewById(R.id.txtNowPlaying);
        txtStatus = findViewById(R.id.txtStatus);
        seekBar = findViewById(R.id.seekBar);
        btnPlayPause = findViewById(R.id.btnPlayPause);
        btnPrev = findViewById(R.id.btnPrev);
        btnNext = findViewById(R.id.btnNext);
        listViewPara = findViewById(R.id.listViewPara);

        loadJson();
        refreshListLabels();

        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, titles);
        listViewPara.setAdapter(adapter);

        queueMissingDownloads();

        listViewPara.setOnItemClickListener((parent, view, position, id) -> playPara(position));

        btnPlayPause.setOnClickListener(v -> {
            if (mediaPlayer == null) {
                playPara(currentIndex);
            } else if (mediaPlayer.isPlaying()) {
                mediaPlayer.pause();
                btnPlayPause.setText("Play");
            } else {
                mediaPlayer.start();
                btnPlayPause.setText("Pause");
            }
        });

        btnPrev.setOnClickListener(v -> {
            if (currentIndex > 0) playPara(currentIndex - 1);
        });

        btnNext.setOnClickListener(v -> {
            if (currentIndex < paras.size() - 1) playPara(currentIndex + 1);
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser && mediaPlayer != null) {
                    mediaPlayer.seekTo(progress);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
    }

    private void loadJson() {
        try {
            InputStream is = getAssets().open("tilawat.json");
            byte[] buffer = new byte[is.available()];
            is.read(buffer);
            is.close();
            JSONArray array = new JSONArray(new String(buffer, StandardCharsets.UTF_8));
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                paras.add(obj.getInt("para"));
                urls.add(obj.getString("url"));
                titles.add("");
            }
        } catch (Exception e) {
            Toast.makeText(this, "JSON Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private File getLocalFile(int paraNum) {
        File dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        String fileName = String.format(Locale.US, "para_%02d.mp3", paraNum);
        return new File(dir, fileName);
    }

    private void refreshListLabels() {
        int offlineCount = 0;
        for (int i = 0; i < paras.size(); i++) {
            int p = paras.get(i);
            boolean downloaded = getLocalFile(p).exists() && getLocalFile(p).length() > 1024;
            if (downloaded) offlineCount++;
            String status = downloaded ? " [Offline]" : " [Online]";
            titles.set(i, String.format(Locale.US, "Para %02d - Qari Liyakot Hossain%s", p, status));
        }
        txtStatus.setText("Offline Ready: " + offlineCount + " / " + paras.size() + " Para");
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void queueMissingDownloads() {
        DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) return;

        for (int i = 0; i < paras.size(); i++) {
            int p = paras.get(i);
            File target = getLocalFile(p);
            if (!target.exists() || target.length() < 1024) {
                if (target.exists()) target.delete();
                String fileName = String.format(Locale.US, "para_%02d.mp3", p);
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(urls.get(i)));
                req.setTitle("Para " + p + " Tilawat");
                req.setDescription("Downloading for offline playback");
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
                req.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_MUSIC, fileName);
                dm.enqueue(req);
            }
        }
    }

    private void playPara(int index) {
        if (index < 0 || index >= paras.size()) return;
        currentIndex = index;
        int paraNum = paras.get(index);
        File localFile = getLocalFile(paraNum);

        refreshListLabels();
        txtNowPlaying.setText("Loading Para " + String.format(Locale.US, "%02d", paraNum) + "...");

        try {
            if (mediaPlayer != null) {
                mediaPlayer.release();
                mediaPlayer = null;
            }

            mediaPlayer = new MediaPlayer();
            mediaPlayer.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());

            if (localFile.exists() && localFile.length() > 1024) {
                mediaPlayer.setDataSource(localFile.getAbsolutePath());
                txtNowPlaying.setText("Playing Offline: Para " + String.format(Locale.US, "%02d", paraNum));
            } else {
                mediaPlayer.setDataSource(urls.get(index));
                txtNowPlaying.setText("Streaming Online: Para " + String.format(Locale.US, "%02d", paraNum));
            }

            mediaPlayer.setOnPreparedListener(mp -> {
                seekBar.setMax(mp.getDuration());
                mp.start();
                btnPlayPause.setText("Pause");
                handler.post(updateSeekBar);
            });

            mediaPlayer.setOnCompletionListener(mp -> {
                if (currentIndex < paras.size() - 1) {
                    playPara(currentIndex + 1);
                } else {
                    btnPlayPause.setText("Play");
                }
            });

            mediaPlayer.prepareAsync();
        } catch (Exception e) {
            Toast.makeText(this, "Playback error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshListLabels();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(updateSeekBar);
        if (mediaPlayer != null) {
            mediaPlayer.release();
            mediaPlayer = null;
        }
    }
}
