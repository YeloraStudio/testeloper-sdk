# One shared button that reports its own presses

The recommended way to count button presses at the [detailed level](README.md#detailed-stats-optional). The app has one button
class or component, the call to `Testeloper.tap` is written once inside it, and a button only gets its name:

```xml
<com.example.app.AppButton app:statName="buy" ... />
```

(Türkçe özet: [aşağıda](#türkçe).)

**Your app already has a shared button?** Do not add a second one. Add a `statName` parameter and the reporting line to
yours. The marked line in each example is all it takes.

How the examples behave:

- One press is one `tap`, sent just before the button's own click code. The press is therefore counted on the page the button
  is on, even when it opens another page. Page tracking stays as it is; it is named under each example.
- A disabled button reports nothing. Looks, click behavior and accessibility come from the framework's own button.
- A button without a `statName` works normally and reports nothing. While the detailed level is off, `tap` does nothing.
- A button that uses `statName` must not call `tap` in its click code too, or the press counts twice.

**Names.** Write a fixed name in the code: 1 to 40 characters (letters, digits, space, `_ . - /`), at most 60 different buttons
per session. Never take it from the button's label, a translated string, typed text or content; a label can hold personal
data. Buttons in list rows share one name (`open product`), without the row's id or title.

The examples call the small helper files of [INSTALL_WITH_AI.md](INSTALL_WITH_AI.md), sections 4 and 5. Replace
`com.example.app` with your package. For a button that cannot use the shared one, call `tap` in its click code
([one-off calls](#one-off-calls)).

## Android Views

`res/values/attrs.xml`:

```xml
<resources>
    <declare-styleable name="AppButton">
        <attr name="statName" format="string" />
    </declare-styleable>
</resources>
```

Extend the button class your app uses now: `AppCompatButton`, or `MaterialButton` with a Material theme. Android calls
`performClick()` for touch, keyboard and TalkBack presses alike.

Java, `AppButton.java`:

```java
package com.example.app;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatButton;

public class AppButton extends AppCompatButton {
    private String statName;

    public AppButton(Context context) {
        super(context);
    }

    public AppButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        readStatName(attrs);
    }

    public AppButton(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        readStatName(attrs);
    }

    /** For buttons created in code. A fixed name, never the label. */
    public void setStatName(String statName) {
        this.statName = statName;
    }

    @Override
    public boolean performClick() {
        if (statName != null && isEnabled()) TesteloperStats.tap(statName); // the reporting line
        return super.performClick();
    }

    private void readStatName(AttributeSet attrs) {
        TypedArray values = getContext().obtainStyledAttributes(attrs, R.styleable.AppButton);
        statName = values.getString(R.styleable.AppButton_statName);
        values.recycle();
    }
}
```

Or Kotlin, `AppButton.kt`:

```kotlin
package com.example.app

import android.content.Context
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatButton

class AppButton : AppCompatButton {
    /** Set it in code or with app:statName. A fixed name, never the label. */
    var statName: String? = null

    constructor(context: Context) : super(context)

    constructor(context: Context, attrs: AttributeSet?) : super(context, attrs) {
        readStatName(attrs)
    }

    constructor(context: Context, attrs: AttributeSet?, defStyleAttr: Int) : super(context, attrs, defStyleAttr) {
        readStatName(attrs)
    }

    override fun performClick(): Boolean {
        if (isEnabled) statName?.let { TesteloperStats.tap(it) } // the reporting line
        return super.performClick()
    }

    private fun readStatName(attrs: AttributeSet?) {
        val values = context.obtainStyledAttributes(attrs, R.styleable.AppButton)
        statName = values.getString(R.styleable.AppButton_statName)
        values.recycle()
    }
}
```

In a layout, with `xmlns:app="http://schemas.android.com/apk/res-auto"` on the root element. Click listeners stay as they are:

```xml
<com.example.app.AppButton
    android:id="@+id/buy"
    android:layout_width="wrap_content"
    android:layout_height="wrap_content"
    android:text="@string/buy_label"
    app:statName="buy" />
```

An `ImageButton` needs its own small class with the same `performClick()`.

Pages: activities are recorded by themselves; a fragment calls `TesteloperStats.screen("name")` in `onResume()`.

## Jetpack Compose

`AppButton.kt`. Add the other `Button` parameters your app uses (`colors`, `shape`) and pass them on.

```kotlin
package com.example.app

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun AppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    statName: String? = null,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    Button(
        onClick = {
            statName?.let { testeloperTap(it) } // the reporting line
            onClick()
        },
        modifier = modifier,
        enabled = enabled,
        content = content,
    )
}
```

```kotlin
AppButton(onClick = { buy() }, statName = "buy") { Text("Buy now") }
```

Pages: `TesteloperPages(navController)` next to the `NavHost`.

## Flutter

`lib/app_button.dart`. Use the button widget your app uses now in place of `ElevatedButton`. Import Material from where
your app does: if it already uses `package:material_ui/material_ui.dart` (newer Flutter versions), replace the first import
with that.

```dart
import 'package:flutter/material.dart';

import 'testeloper.dart';

class AppButton extends StatelessWidget {
  const AppButton({super.key, required this.onPressed, required this.child, this.statName, this.style});

  /// Null disables the button, as in every Flutter button.
  final VoidCallback? onPressed;
  final Widget child;

  /// A fixed name, never the label.
  final String? statName;
  final ButtonStyle? style;

  @override
  Widget build(BuildContext context) {
    final onPressed = this.onPressed;
    final statName = this.statName;
    return ElevatedButton(
      style: style,
      onPressed: onPressed == null
          ? null
          : () {
              if (statName != null) testeloperTap(statName); // the reporting line
              onPressed();
            },
      child: child,
    );
  }
}
```

```dart
AppButton(statName: 'buy', onPressed: buy, child: const Text('Buy now'))
```

Pages: `TesteloperObserver` in `navigatorObservers`.

## React Native

`AppButton.js`. `Pressable` has no look of its own: pass `style`, or use the touchable your app uses now.

```jsx
import React from 'react';
import {Pressable} from 'react-native';
import {tap} from './testeloper';

export function AppButton({statName, onPress, ...rest}) {
  const press = event => {
    if (statName) tap(statName); // the reporting line
    return onPress(event);
  };
  return <Pressable accessibilityRole="button" {...rest} onPress={onPress ? press : undefined} />;
}
```

```jsx
<AppButton statName="buy" onPress={buy} disabled={!ready}>
  <Text>Buy now</Text>
</AppButton>
```

In TypeScript the props are `PressableProps & {statName?: string}`. On React 18 and older, wrap the component in `forwardRef` if
a caller passes a `ref`.

Pages: `onReady` and `onStateChange` of the navigation container.

## Unity

For uGUI buttons. `Assets/Scripts/AppButton.cs`:

```csharp
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

public class AppButton : Button
{
    [SerializeField] private string statName; // a fixed name, never the label

    public override void OnPointerClick(PointerEventData eventData)
    {
        if (eventData.button == PointerEventData.InputButton.Left) Report();
        base.OnPointerClick(eventData);
    }

    // Keyboard and gamepad presses.
    public override void OnSubmit(BaseEventData eventData)
    {
        Report();
        base.OnSubmit(eventData);
    }

    private void Report()
    {
        if (!string.IsNullOrEmpty(statName) && IsActive() && IsInteractable()) TesteloperBridge.Tap(statName); // the reporting line
    }
}
```

Unity's own Inspector for buttons hides added fields. `Assets/Editor/AppButtonEditor.cs` shows the name:

```csharp
using UnityEditor;
using UnityEditor.UI;

[CustomEditor(typeof(AppButton), true)]
[CanEditMultipleObjects]
public class AppButtonEditor : ButtonEditor
{
    public override void OnInspectorGUI()
    {
        serializedObject.Update();
        EditorGUILayout.PropertyField(serializedObject.FindProperty("statName"));
        serializedObject.ApplyModifiedProperties();
        base.OnInspectorGUI();
    }
}
```

To turn an existing `Button` into an `AppButton` without losing its `onClick` list and references, switch the Inspector to Debug
and drag `AppButton.cs` onto the component's Script field. Do it on the prefab if the buttons come from one.

Pages: `TesteloperBridge.Page("name")` when a scene or panel opens.

## One-off calls

For a single button, or a control that is not a button, call the same helper as the first line of its click code. Any app can do
this instead of using a shared button:

| Framework | Call |
|---|---|
| Android Views | `TesteloperStats.tap("buy");` |
| Jetpack Compose | `testeloperTap("buy")` |
| Flutter | `testeloperTap('buy');` |
| React Native | `tap('buy');` |
| Unity | `TesteloperBridge.Tap("buy");` |

## Before production

Keep the shared button and delete only its reporting line. The `statName` values left in the app then do nothing.

## Türkçe

Düğme basışlarını saymanın önerilen yolu: uygulamada tek bir ortak düğme sınıfı ya da bileşeni olsun, `Testeloper.tap` çağrısı
yalnız onun içinde bir kez yazılsın. Düğmeyi kullanan yer sadece `statName` ile sabit bir ad verir.

- Uygulamanızda zaten ortak bir düğme varsa yenisini eklemeyin; ona `statName` parametresini ve örneklerde
  `the reporting line` diye işaretli satırı ekleyin.
- Basış, düğmenin kendi işinden hemen önce bildirilir; bu yüzden düğmenin bulunduğu sayfaya yazılır. Sayfa takibi aynı kalır.
- Devre dışı düğme ve adı olmayan düğme bildirim yapmaz. Ayrıntılı düzey kapalıyken `tap` hiçbir şey yapmaz.
- Adı kodda siz yazın. Düğmenin üzerindeki yazıdan, çeviri metninden, yazılan metinden ya da içerikten almayın; bunlarda kişisel
  veri olabilir.
- Ortak düğmeyi kullanamayan yerde `tap` çağrısını tıklama kodunun ilk satırına yazın ([tek tek çağrılar](#one-off-calls)).
- Üretime çıkmadan önce ortak düğme kalır, yalnız bildirim satırı silinir.
