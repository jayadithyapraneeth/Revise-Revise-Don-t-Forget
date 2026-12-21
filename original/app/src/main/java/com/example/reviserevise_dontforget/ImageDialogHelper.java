package com.example.reviserevise_dontforget;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import java.util.ArrayList;
import java.util.List;

public class ImageDialogHelper {
    
    public static void showImageDialog(Context context, List<byte[]> imagesData, int startIndex, String title) {
        if (imagesData == null || imagesData.isEmpty()) {
            return;
        }
        
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_image_viewer);
        dialog.setCancelable(true);
        
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        
        ViewPager2 viewPager = dialog.findViewById(R.id.imageViewPager);
        ImageView closeButton = dialog.findViewById(R.id.closeImageDialog);
        TextView titleText = dialog.findViewById(R.id.imageDialogTitle);
        TextView counterText = dialog.findViewById(R.id.imageCounter);
        
        // Convert byte arrays to bitmaps
        List<Bitmap> bitmaps = new ArrayList<>();
        for (byte[] data : imagesData) {
            Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
            if (bitmap != null) {
                bitmaps.add(bitmap);
            }
        }
        
        if (bitmaps.isEmpty()) return;

        // Set up adapter
        if (context instanceof FragmentActivity) {
            ImagePagerAdapter adapter = new ImagePagerAdapter((FragmentActivity) context, bitmaps);
            viewPager.setAdapter(adapter);
            viewPager.setCurrentItem(startIndex, false);
            
            if (bitmaps.size() > 1) {
                counterText.setVisibility(View.VISIBLE);
                counterText.setText((startIndex + 1) + "/" + bitmaps.size());
                viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
                    @Override
                    public void onPageSelected(int position) {
                        counterText.setText((position + 1) + "/" + bitmaps.size());
                    }
                });
            } else {
                counterText.setVisibility(View.GONE);
            }
        }
        
        // Set title
        titleText.setText(title != null ? title : "Images");
        
        // Close button
        closeButton.setOnClickListener(v -> dialog.dismiss());
        
        dialog.show();
    }
    
    // Compatibility method
    public static void showImageDialog(Context context, byte[] imageData, String title) {
        List<byte[]> list = new ArrayList<>();
        if (imageData != null) list.add(imageData);
        showImageDialog(context, list, 0, title);
    }
    
    static class ImagePagerAdapter extends FragmentStateAdapter {
        private final List<Bitmap> images;
        
        public ImagePagerAdapter(FragmentActivity activity, List<Bitmap> images) {
            super(activity);
            this.images = images;
        }
        
        @Override
        public Fragment createFragment(int position) {
            return ImageFragment.newInstance(images.get(position));
        }
        
        @Override
        public int getItemCount() {
            return images.size();
        }
    }
    
    public static class ImageFragment extends Fragment {
        private static final String ARG_IMAGE = "image";
        
        public static ImageFragment newInstance(Bitmap bitmap) {
            ImageFragment fragment = new ImageFragment();
            Bundle args = new Bundle();
            args.putParcelable(ARG_IMAGE, bitmap);
            fragment.setArguments(args);
            return fragment;
        }
        
        @Override
        public View onCreateView(LayoutInflater inflater, ViewGroup container,
                                 Bundle savedInstanceState) {
            View view = inflater.inflate(R.layout.fragment_image_slide, container, false);
            ImageView imageView = view.findViewById(R.id.slideImageView);
            
            if (getArguments() != null) {
                Bitmap bitmap = getArguments().getParcelable(ARG_IMAGE);
                if (bitmap != null) {
                    imageView.setImageBitmap(bitmap);
                }
            }
            
            return view;
        }
    }
}
