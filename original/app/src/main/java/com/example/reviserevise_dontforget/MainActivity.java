package com.example.reviserevise_dontforget;

import android.os.Bundle;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Button;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.widgetLayout), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        Button button = findViewById(R.id.button);
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                EditText editText = findViewById(R.id.Title);
                String Title = editText.getText().toString();
                editText = findViewById(R.id.BulletPoints);
                String Bulletpoints = editText.getText().toString();
                TextView textview = findViewById(R.id.textview);
                textview.setText(Title + "\n " + Bulletpoints);//altering the previous text on the top
            }
        });
//                    if (status1 == 0) {

//                    } else if(status1 == 1) {//may be second revision is scheduled today
//                            if (status2 == 0) {
//                                todaystopics.put(revisionschedule.getString(0), 2);// consistent second revision
//                                todaystopicscount++;
//                                continue;
//                            } else {
//                                if (status2 == 1) {
//                                    if (status3 == 0) {//status3 must equal to 0
//                                        todaystopics.put(revisionschedule.getString(0), 2);// consistent third revision
//                                        todaystopicscount++;
//                                        continue;
//                                    } else {
//                                        if (status3 >= 2) {
//                                            todaystopics.put(revisionschedule.getString(0), 2);//pending third revision
//                                            pendingtopicscount++;
//                                            continue;
//                                        } else {
//                                            //error
//                                        }
//                                    }
//
//                                } else if (status2 >= 2) {
//                                    todaystopics.put(revisionschedule.getString(0), 2);//pending second revision
//                                    pendingtopicscount++;
//                                    continue;
//                                } else {
//                                    //error
//                                }
//                            }
//                        } else if (status1 >= 2) {
//                            todaystopics.put(revisionschedule.getString(0), 2);//pending first revision
//                            pendingtopicscount++;
//                            continue;
//                        } else {
//                            //error
//                        }
//                    }
//
//                }
//            } else {
//                todaystopicscount = 0;
//                pendingtopicscount = 0;
//            }
    }
}
