package com.example.spotifyclone.util;

import android.content.Context;
import android.content.Intent;

import com.example.spotifyclone.R;
import com.example.spotifyclone.model.Song;

public final class ShareHelper {

    private ShareHelper() { }

    /**
     * IMPLICIT INTENT: no target app is named. ACTION_SEND + text/plain makes Android show
     * the system chooser with every app able to receive text (Messages, Mail, Zalo...).
     */
    public static void shareSong(Context context, Song song) {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_subject));
        send.putExtra(Intent.EXTRA_TEXT,
                context.getString(R.string.share_text, song.getTitle(), song.getArtist(), song.getAlbum()));
        context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser)));
    }
}
