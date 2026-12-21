package com.example.reviserevise_dontforget;

import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsetsController;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;

import java.util.List;

public class ReadTopic extends AppCompatActivity {

    private String topicId;
    private List<byte[]> imagesList;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        
        setContentView(R.layout.activity_read_topic);
        
        View contentScroll = findViewById(R.id.contentScroll);
        ViewCompat.setOnApplyWindowInsetsListener(contentScroll, (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), systemBars.bottom);
            return insets;
        });

        Intent intent = getIntent();
        topicId = intent.getStringExtra("topicID");
        
        MaterialButton markCompleteBtn = findViewById(R.id.markCompleteBtn);
        if (markCompleteBtn != null) {
            markCompleteBtn.setOnClickListener(v -> markAsRevisionComplete());
        }
    }

    private void markAsRevisionComplete() {
        if (topicId == null) return;
        AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
        if (db.markAsRead(topicId) == 1) {
            Toast.makeText(this, "Marked as revision complete \u2705", Toast.LENGTH_SHORT).show();
            AppWidgetProvider.refreshWidget(this);
            finish();
        } else {
            Toast.makeText(this, "Already revised or not due for today", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (topicId == null) return;

        AddAndRetrieveTopic db = new AddAndRetrieveTopic(this);
        Cursor content = db.retrieveTopic(topicId);
        
        if (content != null && content.moveToFirst()) {
            TextView date = findViewById(R.id.dateuploaded);
            date.setText(db.getDisplayDate(content.getString(0)));

            TextView titlelabel = findViewById(R.id.actualtitle);
            titlelabel.setText(content.getString(1));

            TextView bulletpointslabel = findViewById(R.id.actualbulletpoints);
            bulletpointslabel.setText(content.getString(2));
            
            content.close();
        }

        // Load multiple images
        imagesList = db.getTopicImages(topicId);
        LinearLayout imagesContainer = findViewById(R.id.readTopicImagesContainer);
        if (imagesContainer != null) {
            imagesContainer.removeAllViews();
            for (int i = 0; i < imagesList.size(); i++) {
                final int index = i;
                ImageView iv = new ImageView(this);
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 0);
                params.height = (int) (getResources().getDisplayMetrics().widthPixels * 9 / 16);
                params.setMargins(0, 0, 0, 16);
                iv.setLayoutParams(params);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                
                Bitmap bitmap = BitmapFactory.decodeByteArray(imagesList.get(i), 0, imagesList.get(i).length);
                if (bitmap != null) {
                    iv.setImageBitmap(bitmap);
                }
                
                iv.setOnClickListener(v -> showImageDialog(index));
                imagesContainer.addView(iv);
            }
        }
    }

    private void showImageDialog(int startIndex) {
        if (imagesList != null && !imagesList.isEmpty()) {
            ImageDialogHelper.showImageDialog(this, imagesList, startIndex, "");
        }
    }

    public void navigateBackToHomescreen(View v) {
        finish();
    }
}
