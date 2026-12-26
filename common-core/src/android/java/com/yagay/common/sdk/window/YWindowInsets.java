package com.yagay.common.sdk.window;

import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.DisplayCutout;
import java.util.WeakHashMap;
import com.yagay.common.sdk.window.YInsetPolicy.Edges;

/** Insets for an application's own window. Never installs a global or injected-host listener. */
public final class YWindowInsets {
    private static final Edges ZERO=new Edges(0,0,0,0);
    // Main-thread owned, with weak view keys and bindings that do not retain views.
    // Works as an AAR or when this source is compiled in a consumer namespace.
    private static final WeakHashMap<View,Binding> bindings=new WeakHashMap<>();
    private YWindowInsets(){}
    private static void mainThread(){
        if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("Window insets require the main thread");
    }
    /** Enable edge-to-edge consistently on API 29+, without relying on deprecated opt-out flags. */
    @SuppressWarnings("deprecation")
    public static void prepare(Window window){
        mainThread();
        if(Build.VERSION.SDK_INT>=30)window.setDecorFitsSystemWindows(false);
        else {
            View decor=window.getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility()|View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                |View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        int mode=window.getAttributes().softInputMode;
        window.setSoftInputMode((mode&~WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST)|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if(Build.VERSION.SDK_INT<35)window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        // Keep the system's three-button contrast protection; app can choose custom painting.
        window.setNavigationBarContrastEnforced(true);
        window.setStatusBarContrastEnforced(false);
    }
    /** Update icon contrast only after the decor is attached. Dark surface => light system icons. */
    @SuppressWarnings("deprecation")
    public static void appearance(Window window,boolean dark){
        mainThread();
        View decor=window.peekDecorView();
        if(decor==null||!decor.isAttachedToWindow())return;
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController controller=decor.getWindowInsetsController();
            if(controller!=null){
                int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(dark?0:mask,mask);
            }
        }else{
            int mask=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            decor.setSystemUiVisibility((decor.getSystemUiVisibility()&~mask)|(dark?0:mask));
        }
    }
    static boolean darkSurface(View root){
        if(root.getBackground() instanceof ColorDrawable d && Color.alpha(d.getColor())==255)return Color.luminance(d.getColor())<0.45f;
        TypedValue background=new TypedValue();
        if(root.getContext().getTheme().resolveAttribute(android.R.attr.colorBackground,background,true)
            && background.type>=TypedValue.TYPE_FIRST_COLOR_INT&&background.type<=TypedValue.TYPE_LAST_COLOR_INT)
            return Color.luminance(background.data)<0.45f;
        return (root.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
    }
    /** Default full safe-content owner: preserve initial padding and consume owned insets once. */
    public static void bind(View root){bind(root,true);}
    /** Use false only when descendants deliberately need the original raw insets. */
    public static void bind(View root,boolean consume){bind(root,consume,null);}
    /** Selected edges, leaving raw insets visible to descendants. Descendants must not apply already-owned edges. */
    public static void bind(View root,YInsetPolicy.Sides sides){bind(root,false,java.util.Objects.requireNonNull(sides));}
    private static void bind(View root,boolean consume,YInsetPolicy.Sides sides){
        mainThread();
        Binding current=bindings.get(root);
        if(current!=null){
            current.consume=consume;current.sides=sides;
            if(root.isAttachedToWindow())root.requestApplyInsets();
            return;
        }
        Binding binding=new Binding(root,consume,sides);
        bindings.put(root,binding);
        root.setOnApplyWindowInsetsListener(binding);
        root.addOnAttachStateChangeListener(binding);
        if(root.isAttachedToWindow())root.requestApplyInsets();
    }
    public static void install(Window window,View root){prepare(window);bind(root);}
    /** Removes only the binding installed by this API. Call before assigning another listener. */
    public static void unbind(View root){
        mainThread();
        Binding binding=bindings.remove(root);
        if(binding==null)return;
        root.removeOnAttachStateChangeListener(binding);
        root.setOnApplyWindowInsetsListener(null);
        binding.apply(root,binding.original);
        if(root.isAttachedToWindow())root.requestApplyInsets();
    }
    private static final class Binding implements View.OnApplyWindowInsetsListener,View.OnAttachStateChangeListener {
        final Edges original;
        boolean consume;YInsetPolicy.Sides sides;
        Binding(View root,boolean consume,YInsetPolicy.Sides sides){
            this.consume=consume;this.sides=sides;
            original=new Edges(root.getPaddingLeft(),root.getPaddingTop(),root.getPaddingRight(),root.getPaddingBottom());
        }
        void apply(View root,Edges p){
            if(root.getPaddingLeft()!=p.left()||root.getPaddingTop()!=p.top()||root.getPaddingRight()!=p.right()||root.getPaddingBottom()!=p.bottom())
                root.setPadding(p.left(),p.top(),p.right(),p.bottom());
        }
        @Override @SuppressWarnings("deprecation")
        public WindowInsets onApplyWindowInsets(View root,WindowInsets insets){
            Edges bars,cutout=ZERO,ime=ZERO;
            if(Build.VERSION.SDK_INT>=30){
                bars=edges(insets.getInsets(WindowInsets.Type.systemBars()));
                cutout=edges(insets.getInsets(WindowInsets.Type.displayCutout()));
                ime=edges(insets.getInsets(WindowInsets.Type.ime()));
            }else{
                // API 29 system window insets include the adjusted keyboard area.
                bars=new Edges(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
                DisplayCutout d=insets.getDisplayCutout();
                if(d!=null)cutout=new Edges(d.getSafeInsetLeft(),d.getSafeInsetTop(),d.getSafeInsetRight(),d.getSafeInsetBottom());
            }
            if(sides==null)apply(root,YInsetPolicy.padding(original,bars,cutout,ime));
            else apply(root,YInsetPolicy.padding(original,bars,cutout,ime,sides));
            if(!consume)return insets;
            if(Build.VERSION.SDK_INT>=30)return WindowInsets.CONSUMED;
            return insets.consumeSystemWindowInsets().consumeStableInsets().consumeDisplayCutout();
        }
        @Override public void onViewAttachedToWindow(View root){root.requestApplyInsets();}
        @Override public void onViewDetachedFromWindow(View root){}
    }
    private static Edges edges(android.graphics.Insets i){return new Edges(i.left,i.top,i.right,i.bottom);}
}
