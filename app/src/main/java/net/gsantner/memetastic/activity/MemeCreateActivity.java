/*#######################################################
 *
 *   Maintained 2016-2023 by Gregor Santner <gsantner AT mailbox DOT org>
 *
 *   License of this file: GNU GPLv3
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
#########################################################*/
package net.gsantner.memetastic.activity;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.provider.MediaStore;
import android.support.annotation.ColorInt;
import android.support.annotation.NonNull;
import android.support.design.widget.Snackbar;
import android.support.v4.content.LocalBroadcastManager;
import android.support.v7.app.AlertDialog;
import android.support.v7.app.AppCompatActivity;
import android.support.v7.widget.Toolbar;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.Toast;

import com.jaredrummler.android.colorpicker.ColorPanelView;
import com.jaredrummler.android.colorpicker.ColorPickerDialog;
import com.jaredrummler.android.colorpicker.ColorPickerDialogListener;

import net.gsantner.memetastic.App;
import net.gsantner.memetastic.data.CaptionDocument;
import net.gsantner.memetastic.data.CaptionDocument.Box;
import net.gsantner.memetastic.ui.CaptionView;
import net.gsantner.memetastic.data.MemeConfig;
import net.gsantner.memetastic.data.MemeData;
import net.gsantner.memetastic.data.MemeEditorElements;
import net.gsantner.memetastic.data.MemeLibConfig;
import net.gsantner.memetastic.service.AssetUpdater;
import net.gsantner.memetastic.ui.FontItemAdapter;
import net.gsantner.memetastic.util.ActivityUtils;
import net.gsantner.memetastic.util.AppCast;
import net.gsantner.memetastic.util.AppSettings;
import net.gsantner.memetastic.util.ContextUtils;
import net.gsantner.memetastic.util.PermissionChecker;
import net.gsantner.opoc.ui.TouchImageView;
import net.gsantner.opoc.util.ShareUtil;

import java.io.File;
import java.io.IOException;
import java.util.Date;
import java.util.Locale;

import butterknife.BindView;
import butterknife.ButterKnife;
import butterknife.OnClick;
import butterknife.OnLongClick;
import butterknife.OnTextChanged;
import io.github.gsantner.memetastic.R;
import other.so.AndroidBug5497Workaround;

/**
 * Activity for creating memes
 */
@SuppressWarnings("ResultOfMethodCallIgnored")
public class MemeCreateActivity extends AppCompatActivity implements ColorPickerDialogListener {
    //########################
    //## Static
    //########################
    public final static int RESULT_MEME_EDITING_FINISHED = 150;
    public final static String EXTRA_IMAGE_PATH = "MemeCreateActivity_EXTRA_IMAGE_PATH";
    public final static String EXTRA_MEMETASTIC_DATA = "MemeCreateActivity_EXTRA_MEMETASTIC_DATA";
    private static final String TAG = MemeCreateActivity.class.getSimpleName();
    //########################
    //## UI Binding
    //########################
    @BindView(R.id.toolbar)
    Toolbar _toolbar;

    @BindView(R.id.memecreate__activity__image)
    CaptionView _imageEditView;

    @BindView(R.id.edit_bar)
    LinearLayout _editBar;

    @BindView(R.id.create_caption)
    EditText _create_caption;

    @BindView(R.id.memecreate__moar_controls__color_picker_for_padding)
    ColorPanelView _paddingColor;

    @BindView(R.id.memecreate__activity__fullscreen_image)
    TouchImageView _fullscreenImageView;

    //#####################
    //## Members
    //#####################
    private static boolean _doubleBackToExitPressedOnce = false;
    CaptionDocument captions;
    private File template;
    private boolean typing;
    private long _memeSavetime = -1;
    private File _predefinedTargetFile = null;
    private App _app;
    private MemeEditorElements _memeEditorElements;
    private Bundle waitingState;
    boolean _bottomContainerVisible = false;
    private View _dialogView;
    private boolean _savedAsMemeTemplate = false;

    //#####################
    //## Methods
    //#####################
    @SuppressWarnings({"unchecked", "ConstantConditions"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (AppSettings.get().isEditorStatusBarHidden()) {
            getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        setContentView(R.layout.memecreate__activity);
        if (AppSettings.get().isEditorStatusBarHidden()) {
            AndroidBug5497Workaround.assistActivity(this);
        }

        // Quit activity if no conf was given
        Intent intent = getIntent();
        String action = intent.getAction();
        String type = intent.getType();
        if (!(Intent.ACTION_SEND.equals(action) && type.startsWith("image/")) &&
                (!getIntent().hasExtra(EXTRA_IMAGE_PATH)) && !(Intent.ACTION_EDIT.equals(action) && type.startsWith("image/"))) {
            finish();
            return;
        }

        // Stop if data is not loaded yet (Try load in onResume, recreate activity in broadcast)
        if (MemeData.isReady()) {
            // Bind Ui
            ButterKnife.bind(this);
            _app = (App) getApplication();

            // Set _toolbar
            setSupportActionBar(_toolbar);
            if (getSupportActionBar() != null) {
                getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            }
            if (!initMemeSettings(savedInstanceState)) {
                return;
            }
            initMoarControlsContainer();
            updateSelection(false);
        } else {
            waitingState = savedInstanceState;
        }
    }

    public boolean initMemeSettings(Bundle savedInstanceState) {
        Bitmap bitmap = extractBitmapFromIntent(getIntent());
        if (bitmap == null) {
            finish();
            return false;
        }
        _memeEditorElements = savedInstanceState == null ? null : (MemeEditorElements) savedInstanceState.getSerializable("memeObj");
        if (_memeEditorElements == null) {
            _memeEditorElements = new MemeEditorElements();
            if (template != null) _memeEditorElements.captions.loadLayout(_app.settings.getLayout(template));
        }
        captions = _memeEditorElements.captions;
        _memeEditorElements.getImageMain().setDisplayImage(bitmap);
        _imageEditView.bind(captions, this::updateSelection);
        refreshBackground();
        return true;
    }

    private void updateSelection(boolean edit) {
        typing = false;
        Box selected = captions.selected();
        int visibility = selected == null ? View.GONE : View.VISIBLE;
        if (!edit || selected == null) {
            InputMethodManager ime = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (ime != null && _create_caption.getWindowToken() != null) {
                ime.hideSoftInputFromWindow(_create_caption.getWindowToken(), 0);
            }
            _create_caption.clearFocus();
        }
        _editBar.setVisibility(visibility);
        findViewById(R.id.duplicate).setVisibility(visibility);
        findViewById(R.id.delete_text).setVisibility(visibility);
        String text = selected == null ? "" : selected.text;
        if (!_create_caption.getText().toString().equals(text)) _create_caption.setText(text);
        if (edit && selected != null) {
            _create_caption.requestFocus();
            _create_caption.setSelection(text.length());
            ActivityUtils.get(this).showSoftKeyboard(_create_caption);
        }
        updateCanvas();
        invalidateOptionsMenu();
    }

    private void updateCanvas() {
        findViewById(R.id.undo).setEnabled(captions.canUndo());
        findViewById(R.id.redo).setEnabled(captions.canRedo());
        _imageEditView.invalidate();
    }

    @OnClick({R.id.add_text, R.id.duplicate, R.id.delete_text, R.id.undo, R.id.redo})
    public void captionAction(View button) {
        switch (button.getId()) {
            case R.id.add_text: captions.add(_app.settings.getLastUsedFont()); break;
            case R.id.duplicate: captions.duplicate(); break;
            case R.id.delete_text: captions.delete(); break;
            case R.id.undo: captions.undo(); break;
            case R.id.redo: captions.redo(); break;
        }
        updateSelection(button.getId() == R.id.add_text);
    }

    public void selectCaption() {
        String[] names = new String[captions.boxes().size()];
        for (int i = 0; i < names.length; i++) {
            String text = captions.boxes().get(i).text;
            names[i] = (i + 1) + ". " + (text.isEmpty() ? getString(R.string.add_text) : text);
        }
        new AlertDialog.Builder(this).setTitle(R.string.select_text).setItems(names, (dialog, index) -> {
            captions.select(index);
            updateSelection(true);
        }).show();
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (_memeEditorElements != null) outState.putSerializable("memeObj", _memeEditorElements);
        else if (waitingState != null) outState.putSerializable("memeObj", waitingState.getSerializable("memeObj"));
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            // Checking if registered may not work always, therefore try to force it
            LocalBroadcastManager.getInstance(this).unregisterReceiver(_localBroadcastReceiver);
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!MemeData.isReady()) {
            LocalBroadcastManager.getInstance(this).registerReceiver(_localBroadcastReceiver, AppCast.getLocalBroadcastFilter());
            new AssetUpdater.LoadAssetsThread(this).start();
            return;
        }

        if (_memeEditorElements == null && !isFinishing()) recreate();
    }

    private BroadcastReceiver _localBroadcastReceiver = new BroadcastReceiver() {
        @SuppressWarnings("unchecked")
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            switch (action) {
                case AppCast.ASSETS_LOADED.ACTION: {
                    recreate();
                }
            }
        }
    };

    private Bitmap extractBitmapFromIntent(final Intent intent) {
        final BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        Bitmap bitmap = null;
        if (intent.getAction() != null && intent.getAction().equals(Intent.ACTION_SEND) && intent.getType().startsWith("image/")) {
            Uri imageURI = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (imageURI != null) {
                try {
                    bitmap = MediaStore.Images.Media.getBitmap(getContentResolver(), imageURI);
                } catch (IOException e) {
                    bitmap = null;
                    e.printStackTrace();
                }
            }
        } else if (intent.getAction() != null && intent.getAction().equals(Intent.ACTION_EDIT) && intent.getType().startsWith("image/")) {
            ShareUtil shu = new ShareUtil(this);
            _predefinedTargetFile = shu.extractFileFromIntent(intent);
            if (_predefinedTargetFile == null) {
                Toast.makeText(this, R.string.the_file_could_not_be_loaded, Toast.LENGTH_SHORT).show();
                finish();
            }
            bitmap = ContextUtils.get().loadImageFromFilesystem(_predefinedTargetFile, _app.settings.getRenderQualityReal());
        } else {
            String imagePath = getIntent().getStringExtra(EXTRA_IMAGE_PATH);
            File source = new File(imagePath);
            MemeData.Image image = MemeData.findImage(source);
            if (image != null && image.isTemplate) template = source;
            bitmap = ContextUtils.get().loadImageFromFilesystem(source, _app.settings.getRenderQualityReal());
        }
        return bitmap;
    }

    // Text settings dialog
    @OnClick(R.id.settings_caption)
    public void openSettingsDialog() {
        if (captions.selected() == null) return;
        typing = false;
        ActivityUtils.get(this).hideSoftKeyboard();
        _dialogView = View.inflate(this, R.layout.ui__memecreate__text_settings, null);

        initTextSettingsPopupDialog(_dialogView);

        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.settings)
                //dialog _dialogView
                .setView(_dialogView)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialogInterface, int i) {
                        //retrieve values of widgets
                        //return focus to _create_caption
                        _create_caption.requestFocus();
                    }
                })
                .setOnDismissListener((di) -> {
                    _toolbar.setVisibility(View.VISIBLE);
                    _imageEditView.setPadding(0, 0, 0, 0);

                })
                .create();

        // Get some more space
        try {
            _toolbar.setVisibility(View.GONE);
            WindowManager.LayoutParams wmlp = dialog.getWindow().getAttributes();
            wmlp.gravity = Gravity.TOP;
            android.graphics.Point p = new android.graphics.Point();
            getWindowManager().getDefaultDisplay().getSize(p);
            _imageEditView.setPadding(0, p.y / 2, 0, 0);
        } catch (Exception ignored) {

        }
        dialog.show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.creatememe__menu, menu);
        ContextUtils cu = new ContextUtils(getApplicationContext());
        cu.tintMenuItems(menu, true, Color.WHITE);
        cu.setSubMenuIconsVisiblity(menu, true);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        menu.findItem(R.id.select_text).setEnabled(captions != null && !captions.boxes().isEmpty());
        menu.findItem(R.id.save_layout).setVisible(template != null);
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (captions == null) return super.onOptionsItemSelected(item);
        switch (item.getItemId()) {
            case R.id.save_layout:
                if (template == null) return false;
                _app.settings.saveLayout(template, captions.layout());
                Toast.makeText(this, captions.boxes().isEmpty() ? R.string.layout_removed : R.string.layout_saved,
                        Toast.LENGTH_SHORT).show();
                return true;
            case R.id.classic_layout:
                captions.classic(_app.settings.getLastUsedFont());
                updateSelection(true);
                return true;
            case R.id.select_text:
                selectCaption();
                return true;
            case R.id.action_share: {
                _app.shareBitmapToOtherApp(_imageEditView.export(), this);
                return true;
            }
            case R.id.action_save: {
                saveMemeToFilesystem(true);
                return true;
            }
            case R.id.action_save_as_template: {
                if (!_savedAsMemeTemplate) {
                    File folder = AssetUpdater.getCustomAssetsDir(AppSettings.get());
                    try {
                        folder.mkdirs();
                        File target = File.createTempFile("MemeTastic_", ".jpg", folder);
                        _savedAsMemeTemplate = ContextUtils.get().writeImageToFile(target, _memeEditorElements.getImageMain().getDisplayImage());
                        if (!_savedAsMemeTemplate) target.delete();
                    } catch (IOException | SecurityException ignored) {
                        _savedAsMemeTemplate = false;
                    }
                    Toast.makeText(this, _savedAsMemeTemplate ? R.string.saved : R.string.template_change_failed,
                            Toast.LENGTH_SHORT).show();
                }
                return true;
            }
            case R.id.action_appearance: {
                toggleMoarControls(false, false);
                ActivityUtils.get(this).hideSoftKeyboard();
                View focusedView = this.getCurrentFocus();
                if (focusedView != null) {
                    ActivityUtils.get(this).hideSoftKeyboard();
                }
                return true;
            }
            case R.id.action_show_original_image: {
                _fullscreenImageView.setImageBitmap(_memeEditorElements.getImageMain().getDisplayImage());
                _fullscreenImageView.setVisibility(View.VISIBLE);
                toggleMoarControls(true, false);
                return true;
            }
            case R.id.action_show_edited_image: {
                _fullscreenImageView.setImageBitmap(_imageEditView.export());
                _fullscreenImageView.setVisibility(View.VISIBLE);
                toggleMoarControls(true, false);
                return true;
            }
        }
        return super.onOptionsItemSelected(item);
    }

    private boolean saveMemeToFilesystem(boolean showDialog) {
        if (!PermissionChecker.doIfPermissionGranted(this)) {
            return false;
        }


        File folder = AssetUpdater.getMemesDir(AppSettings.get());
        if (_memeSavetime < 0) {
            _memeSavetime = System.currentTimeMillis();
        }

        String filename = String.format(Locale.getDefault(), "%s_%s.jpg", getString(R.string.app_name), AssetUpdater.FORMAT_MINUTE_FILE.format(new Date(_memeSavetime)));
        File fullpath = _predefinedTargetFile != null ? _predefinedTargetFile : new File(folder, filename);
        boolean wasSaved = ContextUtils.get().writeImageToFile(fullpath, _imageEditView.export());
        if (wasSaved && showDialog) {

            AlertDialog.Builder dialog = new AlertDialog.Builder(this);
            dialog.setTitle(R.string.successfully_saved)
                    .setMessage(R.string.saved_meme_successfully__appspecific)
                    .setNegativeButton(R.string.keep_editing, null)
                    .setNeutralButton(R.string.share_meme__appspecific, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialogInterface, int i) {
                            _app.shareBitmapToOtherApp(_imageEditView.export(), MemeCreateActivity.this);
                        }
                    })
                    .setPositiveButton(R.string.close, (dialog1, which) -> finish());
            dialog.show();
        }
        if (wasSaved) {
            MemeConfig.Image confImage = AssetUpdater.generateImageEntry(folder, filename, new String[0]);
            MemeData.Image dataImage = new MemeData.Image();
            dataImage.conf = confImage;
            dataImage.fullPath = fullpath;
            dataImage.isTemplate = false;
            MemeData.getCreatedMemes().add(dataImage);
        }
        return wasSaved;
    }

    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        PermissionChecker.checkPermissionResult(this, requestCode, permissions, grantResults);
    }

    public void toggleMoarControls(boolean forceVisibile, boolean visible) {
        _bottomContainerVisible = !_bottomContainerVisible;
        if (forceVisibile) {
            _bottomContainerVisible = visible;
        }

        _editBar.setVisibility(_bottomContainerVisible || captions.selected() == null ? View.GONE : View.VISIBLE);
        findViewById(R.id.caption_tools).setVisibility(_bottomContainerVisible ? View.GONE : View.VISIBLE);
        _toolbar.setVisibility(_bottomContainerVisible ? View.GONE : View.VISIBLE);

        // higher weightRatio means the conf is more wide, so below _dialogView can be higher
        // 100 is the max weight, 55 means the below _dialogView is a little more weighted
        Bitmap curImg = _memeEditorElements.getImageMain().getDisplayImage();
        int weight = (int) (55f * (1 + ((curImg.getWidth() / (float) curImg.getHeight()) / 10f)));
        weight = Math.min(weight, 75);

        // Set weights. If _bottomContainerVisible == false -> Hide them = 0 weight
        View container = findViewById(R.id.memecreate__activity__image_container);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) container.getLayoutParams();
        lp.height = 0;
        lp.weight = _bottomContainerVisible ? 100 - weight : 100;
        container.setLayoutParams(lp);
        container = findViewById(R.id.memecreate__activity__moar_controls_container);
        container.setVisibility(_bottomContainerVisible ? View.VISIBLE : View.GONE);
        lp = (LinearLayout.LayoutParams) container.getLayoutParams();
        lp.height = 0;
        lp.weight = _bottomContainerVisible ? weight : 0;
        container.setLayoutParams(lp);
    }

    private void initTextSettingsPopupDialog(View view) {
        SeekBar textSize = view.findViewById(R.id.meme_dialog__seek_font_size);
        View textBackGroundColor = view.findViewById(R.id.meme_dialog__color_picker_for_text);
        View textBorderColor = view.findViewById(R.id.meme_dialog__color_picker_for_border);
        Switch allCapsSwitch = view.findViewById(R.id.meme_dialog__toggle_all_caps);
        Spinner fontDropDown = view.findViewById(R.id.meme_dialog__dropdown_font);

        FontItemAdapter fontAdapter = new FontItemAdapter(this,
                android.R.layout.simple_list_item_1, MemeData.getFonts(),
                false, getString(R.string.font));
        fontDropDown.setAdapter(fontAdapter);
        Box box = captions.selected();
        fontAdapter.setSelectedFont(fontDropDown, MemeData.findFont(new File(box.font)));
        textBackGroundColor.setBackgroundColor(box.color);
        textBorderColor.setBackgroundColor(box.outline);
        allCapsSwitch.setChecked(box.caps);
        textSize.setMax(MemeLibConfig.FONT_SIZES.MAX - MemeLibConfig.FONT_SIZES.MIN);
        textSize.setProgress(box.size - MemeLibConfig.FONT_SIZES.MIN);
        textBackGroundColor.setOnClickListener(v -> showColorDialog(v.getId(), box.color));
        textBorderColor.setOnClickListener(v -> showColorDialog(v.getId(), box.outline));
        fontDropDown.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View item, int position, long id) {
                MemeData.Font font = fontAdapter.getItem(position);
                if (font == null || font.equals(MemeData.findFont(new File(box.font)))) return;
                captions.checkpoint();
                box.font = font.fullPath.getAbsolutePath();
                _app.settings.setLastUsedFont(box.font);
                updateCanvas();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        SeekBar angle = view.findViewById(R.id.caption_angle);
        android.widget.TextView degrees = view.findViewById(R.id.angle_value);
        degrees.setText(getString(R.string.caption_degrees, box.rotation));
        angle.setProgress(180 + box.rotation);
        view.findViewById(R.id.reset_angle).setOnClickListener(v -> angle.setProgress(180));
        SeekBar.OnSeekBarChangeListener slider = new SeekBar.OnSeekBarChangeListener() {
            boolean tracking;
            @Override public void onStartTrackingTouch(SeekBar bar) { tracking = false; }
            @Override public void onStopTrackingTouch(SeekBar bar) { tracking = false; }
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser && bar != angle) return;
                if (!tracking) captions.checkpoint();
                tracking = bar.isPressed();
                if (bar == angle) {
                    box.rotation = progress - 180;
                    degrees.setText(getString(R.string.caption_degrees, box.rotation));
                } else {
                    box.size = progress + MemeLibConfig.FONT_SIZES.MIN;
                }
                updateCanvas();
            }
        };
        textSize.setOnSeekBarChangeListener(slider);
        angle.setOnSeekBarChangeListener(slider);
        allCapsSwitch.setOnCheckedChangeListener((button, enabled) -> {
            captions.checkpoint();
            box.caps = enabled;
            updateCanvas();
        });
    }

    private void initMoarControlsContainer() {
        final Button rotateButton = ButterKnife.findById(this, R.id.memecreate__moar_controls__rotate_plus_90deg);
        final SeekBar seekPaddingSize = ButterKnife.findById(this, R.id.memecreate__moar_controls__seek_padding_size);
        final ColorPanelView colorPickerPadding = ButterKnife.findById(this, R.id.memecreate__moar_controls__color_picker_for_padding);

        // Apply existing settings
        _paddingColor.setColor(_memeEditorElements.getImageMain().getPaddingColor());
        seekPaddingSize.setProgress(_memeEditorElements.getImageMain().getPadding());


        //
        //  Add bottom sheet listeners
        //
        View.OnClickListener colorListener = v -> {
            showColorDialog(R.id.memecreate__moar_controls__color_picker_for_padding, _memeEditorElements.getImageMain().getPaddingColor());
            refreshBackground();
        };
        colorPickerPadding.setOnClickListener(colorListener);

        seekPaddingSize.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                _memeEditorElements.getImageMain().setPadding(progress);
                refreshBackground();
            }
        });
        rotateButton.setOnClickListener(v -> {
            _memeEditorElements.getImageMain().setRotationDeg((_memeEditorElements.getImageMain().getRotationDeg() + 90) % 360);
            refreshBackground();
        });
    }

    private void showColorDialog(int id, @ColorInt int color) {
        ColorPickerDialog.newBuilder()
                .setDialogId(id)
                .setColor(color)
                .setPresets(MemeLibConfig.MEME_COLORS.ALL)
                .setCustomButtonText(R.string.palette)
                .setPresetsButtonText(R.string.presets)
                .setDialogTitle(R.string.select_color)
                .setSelectedButtonText(android.R.string.ok)
                .show(this);
    }

    @OnClick(R.id.memecreate__activity__fullscreen_image)
    public void onFullScreenImageClicked() {
        _fullscreenImageView.setVisibility(View.INVISIBLE);
        _fullscreenImageView.setImageDrawable(null);
        toggleMoarControls(true, false);
    }

    @OnLongClick(R.id.memecreate__activity__fullscreen_image)
    public boolean onFullScreenImageLongClicked() {
        _fullscreenImageView.setRotation((_fullscreenImageView.getRotation() + 90) % 360);
        return true;
    }


    @Override
    public void onColorSelected(int id, @ColorInt int colorInt) {
        if (id == R.id.memecreate__moar_controls__color_picker_for_padding) {
            _memeEditorElements.getImageMain().setPaddingColor(colorInt);
            _paddingColor.setColor(colorInt);
            refreshBackground();
            return;
        }
        Box box = captions.selected();
        if (box == null) return;
        captions.checkpoint();
        if (id == R.id.meme_dialog__color_picker_for_border) box.outline = colorInt;
        else box.color = colorInt;
        if (_dialogView != null) _dialogView.findViewById(id).setBackgroundColor(colorInt);
        updateCanvas();
    }

    @Override
    public void onDialogDismissed(int id) {
    }

    private void refreshBackground() {
        MemeEditorElements memeEditorElements = _memeEditorElements;
        // prepare canvas
        Bitmap bitmap = memeEditorElements.getImageMain().getDisplayImage();

        if (memeEditorElements.getImageMain().getRotationDeg() != 0) {
            Matrix matrix = new Matrix();
            matrix.postRotate(memeEditorElements.getImageMain().getRotationDeg());
            bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
        }

        double pad = 1 + memeEditorElements.getImageMain().getPadding() / 100.0;
        if (pad > 1.01) {
            Bitmap workBmp = Bitmap.createBitmap((int) (bitmap.getWidth() * pad), (int) (bitmap.getHeight() * pad), Bitmap.Config.ARGB_8888);
            Canvas can = new Canvas(workBmp);
            //can.drawARGB(0xFF, 0xFF, 0xFF, 0xFF); //This represents White color
            can.drawColor(memeEditorElements.getImageMain().getPaddingColor());
            can.drawBitmap(bitmap, (int) ((workBmp.getWidth() - bitmap.getWidth()) / 2.0), (int) ((workBmp.getHeight() - bitmap.getHeight()) / 2.0), null);
            bitmap = workBmp;
        }

        _imageEditView.setImageBitmap(bitmap);
    }

    @OnTextChanged(value = R.id.create_caption, callback = OnTextChanged.Callback.TEXT_CHANGED)
    public void onCaptionChanged(CharSequence text) {
        if (captions == null || captions.selected() == null || captions.selected().text.contentEquals(text)) return;
        if (!typing) captions.checkpoint();
        typing = true;
        captions.selected().text = text.toString();
        updateCanvas();
    }

    @OnClick(R.id.done_caption)
    public void settingsDone() {
        captions.select(-1);
        updateSelection(false);
    }

    @OnClick(R.id.memecreate__moar_controls__layout)
    void onBottomContainerClicked() {
        toggleMoarControls(true, false);
    }

    @Override
    public void onBackPressed() {
        if (captions == null) { finish(); return; }
        boolean hasTextInput = captions.hasText();

        if (_fullscreenImageView.getVisibility() == View.VISIBLE) {
            onFullScreenImageClicked();
            return;
        }

        // Close views above
        if (_bottomContainerVisible) {
            toggleMoarControls(true, false);
            return;
        }

        if (_editBar.getVisibility() != View.GONE) {
            settingsDone();
            return;
        }

        // Auto save if option checked
        if (hasTextInput && _app.settings.isAutoSaveMeme()) {
            if (saveMemeToFilesystem(false)) {
                finish();
                return;
            }
        }

        // Close if no input
        if (!hasTextInput) {
            finish();
            return;
        }

        // Else wait for double back-press
        if (_doubleBackToExitPressedOnce) {
            super.onBackPressed();
            return;
        }
        _doubleBackToExitPressedOnce = true;
        Snackbar.make(findViewById(android.R.id.content), R.string.press_back_again_to_stop_editing__appspecific, Snackbar.LENGTH_SHORT).show();
        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                _doubleBackToExitPressedOnce = false;
            }
        }, 2000);
    }
}