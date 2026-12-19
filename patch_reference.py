import io

ROOT = '/downloads/amrai/'


def sub(path, a, b):
    p = ROOT + path
    s = io.open(p, encoding='utf-8').read()
    assert a in s, (path, a[:70])
    io.open(p, 'w', encoding='utf-8').write(s.replace(a, b, 1))


# ---- settings store: reference link ----
sub('app/src/main/java/com/manhazem/amrai/SettingsStore.kt',
    '''    var filterEnabled: Boolean''',
    '''    /** Optional link to a newer copy of the programming reference. */
    var referenceUrl: String
        get() = prefs.getString("refUrl", "") ?: ""
        set(value) {
            prefs.edit().putString("refUrl", value.trim()).apply()
        }

    var filterEnabled: Boolean''')

# ---- main activity: reference in the prompt ----
sub('app/src/main/java/com/manhazem/amrai/MainActivity.kt',
    '''        val history = chat.all().filter { !it.blocked }
        val system = store.systemPrompt()''',
    '''        val history = chat.all().filter { !it.blocked }
        val local = store.engine == "local"
        val sections = try {
            ReferenceStore(this).sections()
        } catch (e: Exception) {
            emptyList()
        }
        val system = PromptBuilder.build(store.systemPrompt(), text, sections, local)''')

sub('app/src/main/java/com/manhazem/amrai/MainActivity.kt',
    '''        val local = store.engine == "local"
        if (!local && store.apiKey.isBlank()) {''',
    '''        if (!local && store.apiKey.isBlank()) {''')

# ---- settings layout: reference card, after the about card ----
ref_card = '''
            <!-- ===== مرجع البرمجة ===== -->
            <LinearLayout
                android:id="@+id/reference_card"
                android:layout_width="match_parent"
                android:layout_height="wrap_content"
                android:layout_marginTop="12dp"
                android:orientation="vertical"
                android:background="@drawable/bg_card"
                android:padding="16dp">

                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="@string/reference_card"
                    android:textColor="@color/accent"
                    android:textSize="13sp"
                    android:textStyle="bold" />

                <TextView
                    android:id="@+id/referenceStatus"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="8dp"
                    android:text="@string/reference_bundled"
                    android:textColor="@color/text_dim"
                    android:textSize="12sp" />

                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="12dp"
                    android:text="@string/reference_link_label"
                    android:textColor="@color/text_dim"
                    android:textSize="12sp" />

                <EditText
                    android:id="@+id/referenceUrl"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="6dp"
                    android:background="@drawable/bg_input"
                    android:hint="@string/reference_link_hint"
                    android:inputType="textUri"
                    android:maxLines="1"
                    android:minHeight="44dp"
                    android:paddingStart="14dp"
                    android:paddingEnd="14dp"
                    android:textColor="@color/text"
                    android:textColorHint="@color/text_dim"
                    android:textSize="13sp" />

                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="8dp"
                    android:orientation="horizontal">

                    <Button
                        android:id="@+id/referenceUpdate"
                        android:layout_width="wrap_content"
                        android:layout_height="44dp"
                        android:background="@drawable/bg_chip"
                        android:minWidth="0dp"
                        android:paddingStart="16dp"
                        android:paddingEnd="16dp"
                        android:text="@string/reference_update"
                        android:textAllCaps="false"
                        android:textColor="@color/accent_ink"
                        android:textSize="13sp"
                        android:textStyle="bold" />

                    <Button
                        android:id="@+id/referenceReset"
                        android:layout_width="wrap_content"
                        android:layout_height="44dp"
                        android:layout_marginStart="8dp"
                        android:background="@drawable/bg_item"
                        android:minWidth="0dp"
                        android:paddingStart="16dp"
                        android:paddingEnd="16dp"
                        android:text="@string/reference_reset"
                        android:textAllCaps="false"
                        android:textColor="@color/text_dim"
                        android:textSize="13sp" />
                </LinearLayout>
            </LinearLayout>
        </LinearLayout>
    </ScrollView>
</LinearLayout>'''

sub('app/src/main/res/layout/activity_settings.xml',
    '''        </LinearLayout>
    </ScrollView>
</LinearLayout>''',
    ref_card)

# ---- strings ----
sub('app/src/main/res/values/strings.xml',
    '''    <string name="repo_url" translatable="false">''',
    '''    <string name="reference_card">مرجع البرمجة</string>
    <string name="reference_bundled">النسخة اللي جوه التطبيق — بتشتغل من غير نت.</string>
    <string name="reference_link_label">لينك ملف أحدث (اختياري)</string>
    <string name="reference_link_hint">https://drive.google.com/…</string>
    <string name="reference_update">حدّث المرجع</string>
    <string name="reference_reset">رجّع نسخة التطبيق</string>
    <string name="repo_url" translatable="false">''')

print("reference wiring done")
