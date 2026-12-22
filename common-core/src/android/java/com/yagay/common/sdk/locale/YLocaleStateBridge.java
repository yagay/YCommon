package com.yagay.common.sdk.locale;

import android.content.Context;
import java.util.Objects;
import java.util.function.Consumer;

/** Native bridge for an app-owned View/Compose/JS adapter. No JS engine dependency or cross-app writes. */
public final class YLocaleStateBridge {
    public record State(String local,String effective,String localeTag){}
    private final YLocaleManager manager;
    public YLocaleStateBridge(Context context){manager=new YLocaleManager(context);}
    public State state(){return new State(manager.localChoice(),manager.effectiveChoice(),manager.effectiveLocale().toLanguageTag());}
    public void setChoice(String choice){manager.setLocalChoice(choice);}
    public AutoCloseable observe(Consumer<State> listener){Objects.requireNonNull(listener);return manager.observe(()->listener.accept(state()));}
}
