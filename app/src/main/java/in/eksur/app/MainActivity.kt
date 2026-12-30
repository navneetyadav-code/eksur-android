package `in`.eksur.app

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executors

/**
 * Stage 4 app shell — Solo mode is the default.
 * Home shows trending songs, search finds real songs, tapping a song
 * resolves it on the server and plays it through the native player.
 * Rooms are opt-in (Stage 6); there is no default room.
 */
class MainActivity : Activity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private lateinit var status: TextView
    private lateinit var nowPlaying: TextView
    private lateinit var miniArtist: TextView
    private lateinit var miniArt: android.widget.ImageView
    private lateinit var playPause: Button
    private lateinit var likeButton: Button
    private lateinit var seekBar: android.widget.SeekBar
    private var seekElapsed: TextView? = null
    private var seekTotal: TextView? = null
    private var seeking = false
    private val ticker = android.os.Handler(android.os.Looper.getMainLooper())
    private lateinit var listView: ListView
    private lateinit var shelfRow: LinearLayout
    private lateinit var songRows: LinearLayout
    private lateinit var jumpBack: LinearLayout
    private var songs: List<Song> = emptyList()
    private var lastQuery = "trending hindi songs"
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var api: ApiClient
    private val artCache = android.util.LruCache<String, android.graphics.Bitmap>(64)
    private var currentSong: Song? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestNotificationPermission()
        api = ApiClient(this)
        val prefs = getSharedPreferences("eksur_app", MODE_PRIVATE)
        if (!prefs.getBoolean("onboarded", false)) {
            showOnboarding()
            return
        }
        showHome()
        handleShareIntent(intent)
    }

    /** Website-matched theme: glass cards, pill buttons, gradient bg. */
    private fun applyTheme(view: android.view.View) {
        when (view) {
            is Button -> {
                view.isAllCaps = false
                view.minHeight = 0; view.minimumHeight = 0
                if (view.tag == "chip" || view.tag == "mini-control") {
                    view.setTextColor(if (view.tag == "chip") Color.WHITE else Ui.TEXT)
                    view.background = if (view.tag == "chip")
                        Ui.glassCard(Ui.dp(this,16).toFloat(), Ui.GLASS_LIGHT) else null
                    view.setPadding(Ui.dp(this,12), 0, Ui.dp(this,12), 0)
                } else if (view.tag == "primary") {
                    view.setTextColor(Color.BLACK)
                    view.setTypeface(view.typeface, android.graphics.Typeface.BOLD)
                    view.background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                        cornerRadius = Ui.dp(this@MainActivity, 24).toFloat()
                        setColor(Ui.GREEN)
                    }
                    view.setPadding(Ui.dp(this,14), 0, Ui.dp(this,14), 0)
                } else if (view.tag == "play-circle") {
                    view.setTextColor(Color.BLACK)
                    view.background = android.graphics.drawable.GradientDrawable().apply {
                        shape = android.graphics.drawable.GradientDrawable.OVAL
                        setColor(Ui.GREEN)
                    }
                    view.setPadding(0, 0, 0, 0)
                } else {
                    view.setTextColor(Color.WHITE)
                    view.background = Ui.glassCard(Ui.dp(this,28).toFloat(), Ui.GLASS_LIGHT)
                    view.setPadding(Ui.dp(this,14), Ui.dp(this,8), Ui.dp(this,14), Ui.dp(this,8))
                }
            }
            is EditText -> {
                view.background = Ui.glassCard(Ui.dp(this,12).toFloat())
                view.setPadding(Ui.dp(this,16), 0, Ui.dp(this,16), 0)
                view.gravity = Gravity.CENTER_VERTICAL
                view.minHeight = Ui.dp(this,44)
            }
            is ViewGroup -> {
                for (i in 0 until view.childCount) applyTheme(view.getChildAt(i))
            }
        }
    }

    private fun themed(root: LinearLayout): LinearLayout {
        root.background = Ui.background()
        applyTheme(root)
        return root
    }

    /** Spotify-compact form control: full width, fixed dp height. */
    private fun formParams(heightDp: Int, topDp: Int = 8) =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, heightDp)
        ).apply { setMargins(0, Ui.dp(this@MainActivity, topDp), 0, 0) }

    private var backAction: (() -> Unit)? = null

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val action = backAction
        if (action != null) {
            backAction = null
            action()
        } else {
            super.onBackPressed()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val shared = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        val url = Regex("https?://\\S+").find(shared)?.value ?: return
        status.text = "Opening shared song…"
        io.execute {
            val found = runCatching { api.resolveLink(url) }.getOrDefault(emptyList())
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (found.isEmpty()) {
                    status.text = "Could not open that link."
                } else {
                    songs = found
                    populateShelf(found)
                    populateRows(found)
                    playSong(found.first())
                }
            }
        }
    }

    private fun markOnboarded() {
        getSharedPreferences("eksur_app", MODE_PRIVATE)
            .edit().putBoolean("onboarded", true).apply()
    }

    private fun showOnboarding() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,56), Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,24))
            setBackgroundColor(Color.parseColor("#05060f"))
        }
        root.addView(android.widget.ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            contentDescription = "EkSur logo"
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,96), Ui.dp(this@MainActivity,96))
                .apply { setMargins(0, 0, 0, Ui.dp(this@MainActivity,16)) }
        })
        root.addView(label("EkSur", 40f, Color.WHITE, bold = true))
        root.addView(label("Ek sur, sab saath", 18f, Color.parseColor("#53bdeb")))
        val intro = label(
            "\nListen alone in Solo mode,\nor create a Room with friends —\none tune, together.\n",
            17f, Color.parseColor("#c7d2dc")
        )
        intro.gravity = Gravity.CENTER
        root.addView(intro)
        root.addView(Button(this).apply {
            tag = "primary"; textSize = 16f; layoutParams = formParams(52, 16)
            text = "Continue as guest"
            setOnClickListener { markOnboarded(); showHome() }
        })
        root.addView(Button(this).apply {
            textSize = 15f; layoutParams = formParams(52)
            text = "Login with email"
            setOnClickListener { showLogin() }
        })
        val version = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName
        }.getOrNull() ?: ""
        root.addView(label("v$version", 12f, Color.parseColor("#5c6a78")))
        setContentView(themed(root))
    }

    private fun showLogin() {
        backAction = { showOnboarding() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,72), Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,24))
            setBackgroundColor(Color.parseColor("#05060f"))
        }
        root.addView(label("Login", 28f, Color.WHITE, bold = true))
        root.addView(label("Same account as the website", 15f, Color.parseColor("#9aa7b4")))
        val email = EditText(this).apply {
            layoutParams = formParams(52, 16); textSize = 16f
            hint = "Email"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7d8a99"))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_NEXT
            if (Build.VERSION.SDK_INT >= 26) setAutofillHints(android.view.View.AUTOFILL_HINT_EMAIL_ADDRESS)
        }
        val password = EditText(this).apply {
            layoutParams = formParams(52); textSize = 16f
            hint = "Password"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7d8a99"))
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            if (Build.VERSION.SDK_INT >= 26) setAutofillHints(android.view.View.AUTOFILL_HINT_PASSWORD)
        }
        val message = label("", 14f, Color.parseColor("#ff8a80")).apply { setPadding(0, Ui.dp(this@MainActivity,8), 0, 0) }
        root.addView(email)
        root.addView(password)
        root.addView(Button(this).apply {
            tag = "mini-control"; text = "Show password"; textSize = 14f
            setTextColor(Ui.ACCENT)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this@MainActivity,44)
            )
            setOnClickListener {
                val hidden = password.inputType and
                    android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD != 0
                password.inputType = android.text.InputType.TYPE_CLASS_TEXT or
                    if (hidden) android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    else android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                text = if (hidden) "Hide password" else "Show password"
                password.setSelection(password.text.length)
            }
        })
        root.addView(message)
        root.addView(Button(this).apply {
            tag = "primary"; textSize = 16f; layoutParams = formParams(52, 12)
            text = "Login"
            setOnClickListener {
                val e = email.text.toString().trim()
                val p = password.text.toString()
                if (e.isEmpty() || p.isEmpty()) {
                    message.text = "Email and password are required."
                    return@setOnClickListener
                }
                message.text = "Logging in…"
                isEnabled = false; text = "Logging in…"
                io.execute {
                    val ok = runCatching { api.loginEmail(e, p) }.getOrDefault(false)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (ok) {
                            markOnboarded()
                            showHome()
                        } else {
                            message.text = "Login failed. Check email and password."
                            val rootView = message.parent as? ViewGroup
                            rootView?.let { rv ->
                                for (i in 0 until rv.childCount) {
                                    val child = rv.getChildAt(i)
                                    if (child is Button && child.tag == "primary") {
                                        child.isEnabled = true; child.text = "Login"
                                    }
                                }
                            }
                        }
                    }
                }
            }
        })
        root.addView(Button(this).apply {
            textSize = 15f; layoutParams = formParams(48)
            text = "Back"
            setOnClickListener { showOnboarding() }
        })
        setContentView(themed(root))
    }

    private var roomClient: RoomClient? = null
    private data class ChatLine(val name: String, val text: String, val time: String)
    private val chatLines = mutableListOf<ChatLine>()

    private fun showRooms() {
        backAction = { roomClient?.disconnect(); roomClient = null; showHome() }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity,16), Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,16), Ui.dp(this@MainActivity,8))
            setBackgroundColor(Color.parseColor("#05060f"))
        }
        root.addView(label("Rooms", 24f, Color.WHITE, bold = true))
        root.addView(label("Create a room or join with a code", 15f, Color.parseColor("#9aa7b4")))
        val roomStatus = label("", 15f, Color.parseColor("#53bdeb"))
        root.addView(roomStatus)
        val nameBox = EditText(this).apply {
            layoutParams = formParams(48, 12); textSize = 15f
            hint = "Room name"
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#7d8a99"))
        }
        val codeBox = EditText(this).apply {
            layoutParams = formParams(48, 16); textSize = 15f
            hint = "Room code (to join)"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(android.text.InputFilter.AllCaps(), android.text.InputFilter.LengthFilter(8))
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#7d8a99"))
        }
        nameBox.tag = "room-form"
        root.addView(nameBox)
        root.addView(Button(this).apply {
            tag = "primary"; textSize = 15f; layoutParams = formParams(48)
            text = "Create room"
            setOnClickListener {
                if (!isEnabled) return@setOnClickListener
                isEnabled = false
                val name = nameBox.text.toString().trim().ifEmpty { "EkSur Room" }
                roomStatus.text = "Creating…"
                io.execute {
                    api.ensureGuestLogin()
                    val client = RoomClient(this@MainActivity)
                    val code = runCatching { client.createRoom(name) }.getOrNull()
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (code == null) {
                            roomStatus.text = "Could not create room."
                            // Re-enable only on failure; success hides the form.
                            val rootView = roomStatus.parent as? android.view.ViewGroup
                            rootView?.let { rv ->
                                for (i in 0 until rv.childCount) {
                                    val child = rv.getChildAt(i)
                                    if (child.tag == "room-form" || child.tag == "primary") child.isEnabled = true
                                }
                            }
                        }
                        else enterRoom(client, code, roomStatus)
                    }
                }
            }
        })
        codeBox.tag = "room-form"
        root.addView(codeBox)
        root.addView(Button(this).apply {
            tag = "room-form"; textSize = 15f; layoutParams = formParams(48)
            text = "Join room"
            setOnClickListener {
                if (!isEnabled) return@setOnClickListener
                val code = codeBox.text.toString().trim().uppercase()
                if (code.isEmpty()) { roomStatus.text = "Enter a room code."; return@setOnClickListener }
                isEnabled = false
                roomStatus.text = "Joining…"
                io.execute {
                    api.ensureGuestLogin()
                    val client = RoomClient(this@MainActivity)
                    val ok = runCatching { client.joinRoom(code) }.getOrDefault(false)
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        if (!ok) {
                            roomStatus.text = "Could not join. Check the code."
                            val rootView = roomStatus.parent as? android.view.ViewGroup
                            rootView?.let { rv ->
                                for (i in 0 until rv.childCount) {
                                    val child = rv.getChildAt(i)
                                    if (child.tag == "room-form" || child.tag == "primary") child.isEnabled = true
                                }
                            }
                        }
                        else enterRoom(client, code, roomStatus)
                    }
                }
            }
        })
        val chatEmpty = label("No messages yet. Say hello.", 14f, Color.parseColor("#9aa7b4")).apply {
            gravity = Gravity.CENTER
            tag = "room-chat"
            visibility = android.view.View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val chatList = ListView(this).apply {
            divider = null; dividerHeight = 0
            tag = "room-chat"
            visibility = android.view.View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        root.addView(chatEmpty)
        root.addView(chatList)
        val chatRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "room-chat"
            visibility = android.view.View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, Ui.dp(this@MainActivity,8), 0, 0) }
        }
        val chatBox = EditText(this).apply {
            hint = "Message…"
            textSize = 15f
            isSingleLine = true
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#7d8a99"))
            layoutParams = LinearLayout.LayoutParams(0, Ui.dp(this@MainActivity,48), 1f)
                .apply { setMargins(0, 0, Ui.dp(this@MainActivity,8), 0) }
        }
        chatRow.addView(chatBox)
        chatRow.addView(Button(this).apply {
            tag = "primary"; text = "➤"; textSize = 18f; contentDescription = "Send message"
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this@MainActivity,48)
            )
            setOnClickListener {
                val text = chatBox.text.toString().trim()
                if (text.isNotEmpty()) {
                    roomClient?.sendChat(text)
                    chatBox.setText("")
                }
            }
        })
        root.addView(chatRow)
        root.addView(Button(this).apply {
            textSize = 15f; layoutParams = formParams(48)
            text = "Back to Solo"
            setOnClickListener {
                roomClient?.disconnect(); roomClient = null
                showHome()
            }
        })
        root.addView(Ui.bottomNav(this, "Rooms") { tab ->
            when (tab) {
                "Home", "Browse" -> { roomClient?.disconnect(); roomClient = null; showHome() }
                else -> showRooms()
            }
        })
        setContentView(themed(root))
        // Keep references for chat updates.
        roomChatList = chatList
        roomStatusView = roomStatus
    }

    private var roomChatList: ListView? = null
    private var roomStatusView: TextView? = null

    private fun enterRoom(client: RoomClient, code: String, roomStatus: TextView) {
        roomClient = client
        // Inside a room the create/join form is noise: hide it.
        val rootView = roomStatus.parent as? android.view.ViewGroup
        if (rootView != null) {
            for (i in 0 until rootView.childCount) {
                val child = rootView.getChildAt(i)
                if (child.tag == "room-form" || child.tag == "primary")
                    child.visibility = android.view.View.GONE
                if (child.tag == "room-chat") child.visibility = android.view.View.VISIBLE
            }
        }
        roomStatus.text = "Room $code · share the code with friends"
        io.execute {
            client.connect(code, object : RoomClient.Listener {
                override fun onChat(name: String, text: String) {
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        chatLines += ChatLine(name, text,
                            java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH)
                                .format(java.util.Date()))
                        (roomChatList?.parent as? ViewGroup)?.let { rv ->
                            for (i in 0 until rv.childCount) {
                                val child = rv.getChildAt(i)
                                if (child is TextView && child.text.startsWith("No messages"))
                                    child.visibility = android.view.View.GONE
                            }
                        }
                        roomChatList?.adapter = object : BaseAdapter() {
                            override fun getCount() = chatLines.size
                            override fun getItem(p: Int) = chatLines[p]
                            override fun getItemId(p: Int) = p.toLong()
                            override fun getView(p: Int, cv: android.view.View?, parent: ViewGroup): android.view.View {
                                val line = chatLines[p]
                                val wrap = LinearLayout(this@MainActivity).apply {
                                    orientation = LinearLayout.VERTICAL
                                    setPadding(0, Ui.dp(this@MainActivity,4), Ui.dp(this@MainActivity,48), Ui.dp(this@MainActivity,4))
                                }
                                val bubble = LinearLayout(this@MainActivity).apply {
                                    orientation = LinearLayout.VERTICAL
                                    background = Ui.glassCard(Ui.dp(this@MainActivity,16).toFloat(), Ui.GLASS_LIGHT)
                                    setPadding(Ui.dp(this@MainActivity,14), Ui.dp(this@MainActivity,8), Ui.dp(this@MainActivity,14), Ui.dp(this@MainActivity,10))
                                    layoutParams = LinearLayout.LayoutParams(
                                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
                                    )
                                }
                                bubble.addView(label("${line.name} · ${line.time}", 12f, Ui.ACCENT, bold = true))
                                bubble.addView(label(line.text, 15f, Color.WHITE))
                                wrap.addView(bubble)
                                return wrap
                            }
                        }
                        roomChatList?.setSelection(chatLines.lastIndex)
                    }
                }
                override fun onPlay(videoId: String, title: String, artist: String, seekToSec: Double) {
                    if (videoId.isBlank()) return
                    playSong(Song(videoId, title.ifBlank { "Room song" }, artist, null))
                }
                override fun onPause() {
                    runOnUiThread { controller?.pause() }
                }
                override fun onStatus(text: String) {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) roomStatusView?.text = text
                    }
                }
            })
        }
    }

    private fun showHome() {
        backAction = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@MainActivity,16), Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,16), Ui.dp(this@MainActivity,8))
            setBackgroundColor(Color.parseColor("#05060f"))
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(android.widget.ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
            )
            addView(content)
        })
        content.addView(label("EkSur", 26f, Color.WHITE, bold = true))
        content.addView(label("Ek sur, sab saath · Solo", 13f, Color.parseColor("#53bdeb")))
        status = label("Loading songs…", 13f, Color.parseColor("#9aa7b4"))
        status.setPadding(0, Ui.dp(this,4), 0, Ui.dp(this,4))
        content.addView(status)

        val searchBox = EditText(this).apply {
            hint = "Search songs"
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#7d8a99"))
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            isSingleLine = true
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity,44)
            )
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                    val query = text.toString().trim()
                    if (query.isNotEmpty()) loadSongs(query)
                    true
                } else false
            }
        }
        content.addView(searchBox)
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((chipLabel, chipQuery) in listOf(
            "Trending" to "trending hindi songs",
            "Hindi" to "hindi hits",
            "Punjabi" to "punjabi hits",
            "English" to "english hits",
            "Lo-fi" to "lofi hindi",
            "Romantic" to "romantic hindi songs"
        )) {
            chips.addView(Button(this).apply {
                text = chipLabel
                tag = "chip"
                textSize = 13f
                minWidth = 0; minimumWidth = 0
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this@MainActivity,32)
                ).apply { setMargins(0, Ui.dp(this@MainActivity,8), Ui.dp(this@MainActivity,8), 0) }
                setOnClickListener { loadSongs(chipQuery) }
            })
        }
        val chipScroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        }
        content.addView(chipScroll)
        jumpBack = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(jumpBack)
        populateJumpBack()
        content.addView(label("Made for you", 23f, Color.WHITE, bold = true).apply {
            setPadding(0, Ui.dp(this@MainActivity,16), 0, Ui.dp(this@MainActivity,8))
        })
        // Spotify shelf: 150dp square tiles, 16dp gap, 8dp radius;
        // next tile peeks at the edge to cue horizontal scroll.
        shelfRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        content.addView(android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, Ui.dp(this@MainActivity,12)) }
            addView(shelfRow)
        })

        content.addView(label("Trending now", 23f, Color.WHITE, bold = true).apply {
            setPadding(0, Ui.dp(this@MainActivity,8), 0, Ui.dp(this@MainActivity,4))
        })
        songRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(songRows)

        val playerCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.glassCard(Ui.dp(this@MainActivity,8).toFloat(), Ui.GLASS)
            setPadding(Ui.dp(this@MainActivity,8), Ui.dp(this@MainActivity,8), Ui.dp(this@MainActivity,8), Ui.dp(this@MainActivity,8))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity,64)
            ).apply { setMargins(0, Ui.dp(this@MainActivity,8), 0, 0) }
        }
        miniArt = android.widget.ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,44), Ui.dp(this@MainActivity,44))
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            background = Ui.glassCard(Ui.dp(this@MainActivity,6).toFloat(), Ui.GLASS_LIGHT)
            clipToOutline = true
        }
        playerCard.addView(miniArt)
        val miniTexts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setPadding(Ui.dp(this@MainActivity,10), 0, Ui.dp(this@MainActivity,4), 0)
        }
        nowPlaying = label("Nothing playing", 15f, Color.WHITE, bold = true)
        nowPlaying.maxLines = 1
        nowPlaying.ellipsize = android.text.TextUtils.TruncateAt.END
        miniTexts.addView(nowPlaying)
        miniArtist = label("Tap a song to play", 13f, Color.parseColor("#9aa7b4"))
        miniArtist.maxLines = 1
        miniArtist.ellipsize = android.text.TextUtils.TruncateAt.END
        miniTexts.addView(miniArtist)
        playerCard.addView(miniTexts)
        // Seek lives in the full player; mini player stays one row.
        seekBar = android.widget.SeekBar(this).apply {
            max = 1000
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(sb: android.widget.SeekBar?) { seeking = true }
                override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {
                    seeking = false
                    val c = controller ?: return
                    if (c.duration > 0) c.seekTo(c.duration * (sb?.progress ?: 0) / 1000)
                }
            })
        }
        fun controlBtn(b: Button): Button = b.apply {
            tag = "mini-control"
            textSize = 18f
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,44), Ui.dp(this@MainActivity,44))
            minWidth = 0; minimumWidth = 0
        }
        likeButton = Button(this).apply {
            text = "♡"; contentDescription = "Like song"
            setOnClickListener { likeCurrent() }
        }
        playerCard.addView(controlBtn(likeButton))
        playPause = Button(this).apply {
            text = "▶"; contentDescription = "Play or pause"
            setOnClickListener { togglePlay() }
        }
        playerCard.addView(controlBtn(playPause))
        playerCard.setOnClickListener { showPlayer() }
        root.addView(playerCard)
        root.addView(Ui.bottomNav(this, "Home") { tab ->
            when (tab) {
                "Rooms", "Chat" -> showRooms()
                "Browse" -> loadSongs("trending hindi songs")
                else -> showHome()
            }
        })
        setContentView(themed(root))

        loadSongs("trending hindi songs")
    }


    /** Full-screen player, Spotify pattern: large artwork, seek with
     *  times, shuffle/prev/play/next/repeat, like, lyrics below. */
    private fun showPlayer() {
        backAction = { showHome() }
        val song = currentSong
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,32), Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,16))
        }
        val art = android.widget.ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this@MainActivity,320))
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            background = Ui.glassCard(Ui.dp(this@MainActivity,8).toFloat(), Ui.GLASS_LIGHT)
            clipToOutline = true
        }
        root.addView(art)
        val imageUrl = song?.image
        if (!imageUrl.isNullOrBlank()) {
            val cached = artCache.get(imageUrl)
            if (cached != null) art.setImageBitmap(cached) else io.execute {
                val bmp = runCatching {
                    val conn = java.net.URL(imageUrl).openConnection()
                    conn.connectTimeout = 5000; conn.readTimeout = 5000
                    decodeSampled(conn.getInputStream())
                }.getOrNull()
                if (bmp != null) {
                    artCache.put(imageUrl, bmp)
                    runOnUiThread { art.setImageBitmap(bmp) }
                }
            }
        }
        root.addView(label(song?.title ?: "Nothing playing", 22f, Color.WHITE, bold = true).apply {
            setPadding(0, Ui.dp(this@MainActivity,16), 0, Ui.dp(this@MainActivity,4)); gravity = Gravity.CENTER
            maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
        })
        root.addView(label(song?.artist ?: "", 15f, Color.parseColor("#9aa7b4")).apply {
            gravity = Gravity.CENTER
        })
        val bigSeek = android.widget.SeekBar(this).apply {
            max = 1000
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, Ui.dp(this@MainActivity,16), 0, 0) }
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, fromUser: Boolean) {}
                override fun onStartTrackingTouch(sb: android.widget.SeekBar?) { seeking = true }
                override fun onStopTrackingTouch(sb: android.widget.SeekBar?) {
                    seeking = false
                    val c = controller ?: return
                    if (c.duration > 0) c.seekTo(c.duration * (sb?.progress ?: 0) / 1000)
                }
            })
        }
        seekBar = bigSeek
        root.addView(bigSeek)
        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }
        seekElapsed = label("0:00", 12f, Color.parseColor("#9aa7b4")).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        seekTotal = label("0:00", 12f, Color.parseColor("#9aa7b4")).apply {
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        timeRow.addView(seekElapsed); timeRow.addView(seekTotal)
        root.addView(timeRow)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        }
        val shuffle = Button(this).apply {
            text = "⇄"; tag = "mini-control"; textSize = 20f
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,48), Ui.dp(this@MainActivity,56))
            setOnClickListener {
                val c = controller ?: return@setOnClickListener
                c.shuffleModeEnabled = !c.shuffleModeEnabled
                setTextColor(if (c.shuffleModeEnabled) Ui.GREEN else Color.WHITE)
            }
        }
        row.addView(shuffle)
        row.addView(Button(this).apply {
            text = "⏮"; textSize = 22f; tag = "mini-control"
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,56), Ui.dp(this@MainActivity,56))
            setOnClickListener { controller?.seekToPreviousMediaItem() }
        })
        playPause = Button(this).apply {
            text = if (controller?.isPlaying == true) "❚❚" else "▶"
            textSize = 24f
            tag = "play-circle"
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,60), Ui.dp(this@MainActivity,60))
            setOnClickListener { togglePlay() }
        }
        row.addView(playPause)
        row.addView(Button(this).apply {
            text = "⏭"; textSize = 22f; tag = "mini-control"
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,56), Ui.dp(this@MainActivity,56))
            setOnClickListener { controller?.seekToNextMediaItem() }
        })
        val repeat = Button(this).apply {
            text = "↻"; tag = "mini-control"; textSize = 20f
            layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,48), Ui.dp(this@MainActivity,56))
            setOnClickListener {
                val c = controller ?: return@setOnClickListener
                c.repeatMode = if (c.repeatMode == Player.REPEAT_MODE_ONE)
                    Player.REPEAT_MODE_OFF else Player.REPEAT_MODE_ONE
                setTextColor(if (c.repeatMode == Player.REPEAT_MODE_ONE) Ui.GREEN else Color.WHITE)
            }
        }
        row.addView(repeat)
        root.addView(row)
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
        }
        likeButton = Button(this).apply {
            text = "♡"
            setOnClickListener { likeCurrent() }
        }
        row2.addView(likeButton)
        row2.addView(Button(this).apply {
            text = "Lyrics"
            setOnClickListener { showLyrics() }
        })
        row2.addView(Button(this).apply {
            text = "⌄"
            setOnClickListener { showHome() }
        })
        root.addView(row2)
        setContentView(themed(root))
        refreshLike()
    }

    /** Decode artwork sampled to ~512px max — full-size decode of
     *  every row was memory-heavy and slow (audit batch 35/36). */
    private fun decodeSampled(input: java.io.InputStream): android.graphics.Bitmap? {
        val bytes = input.readBytes()
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 512 && bounds.outHeight / (sample * 2) >= 512) sample *= 2
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    /** Load artwork into [view] from cache or network, once per URL. */
    private fun loadArt(view: android.widget.ImageView, imageUrl: String?) {
        if (imageUrl.isNullOrBlank() || view.tag == imageUrl) return
        view.tag = imageUrl
        val cached = artCache.get(imageUrl)
        if (cached != null) { view.setImageBitmap(cached); return }
        io.execute {
            val bmp = runCatching {
                val conn = java.net.URL(imageUrl).openConnection()
                conn.connectTimeout = 5000; conn.readTimeout = 5000
                decodeSampled(conn.getInputStream())
            }.getOrNull()
            runOnUiThread {
                if (view.tag != imageUrl) return@runOnUiThread
                if (bmp != null) { artCache.put(imageUrl, bmp); view.setImageBitmap(bmp) }
                else view.setImageDrawable(null) // glass placeholder stays
            }
        }
    }

    /** Spotify shelf tiles from the first loaded songs. */
    private fun populateShelf(found: List<Song>) {
        if (!::shelfRow.isInitialized) return
        shelfRow.removeAllViews()
        for (song in found.take(8)) {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(this@MainActivity,150), ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, Ui.dp(this@MainActivity,16), 0) }
                setOnClickListener { playSong(song) }
            }
            val art = android.widget.ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    Ui.dp(this@MainActivity,150), Ui.dp(this@MainActivity,150)
                )
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                background = Ui.glassCard(Ui.dp(this@MainActivity,8).toFloat(), Ui.GLASS_LIGHT)
                clipToOutline = true
                contentDescription = song.title
            }
            loadArt(art, song.image)
            tile.addView(art)
            tile.addView(label(song.title, 15f, Color.WHITE, bold = true).apply {
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, Ui.dp(this@MainActivity,8), 0, 0)
            })
            tile.addView(label(song.artist, 13f, Color.parseColor("#9aa7b4")).apply {
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            })
            shelfRow.addView(tile)
        }
    }

    private fun recentSongs(): List<Song> {
        val raw = getSharedPreferences("eksur_app", MODE_PRIVATE).getString("recent", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Song(o.getString("id"), o.getString("title"), o.getString("artist"),
                    o.optString("image").ifBlank { null })
            }
        }.getOrDefault(emptyList())
    }

    private fun saveRecent(song: Song) {
        val list = (listOf(song) + recentSongs().filter { it.id != song.id }).take(6)
        val arr = org.json.JSONArray()
        list.forEach { arr.put(org.json.JSONObject()
            .put("id", it.id).put("title", it.title).put("artist", it.artist)
            .put("image", it.image ?: "")) }
        getSharedPreferences("eksur_app", MODE_PRIVATE).edit()
            .putString("recent", arr.toString()).apply()
    }

    /** Spotify Jump back in: small familiar tiles, 2 per row. */
    private fun populateJumpBack() {
        if (!::jumpBack.isInitialized) return
        jumpBack.removeAllViews()
        val recent = recentSongs()
        if (recent.isEmpty()) return
        jumpBack.addView(label("Jump back in", 23f, Color.WHITE, bold = true).apply {
            setPadding(0, Ui.dp(this@MainActivity,16), 0, Ui.dp(this@MainActivity,8))
        })
        recent.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { song ->
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = Ui.glassCard(Ui.dp(this@MainActivity,6).toFloat(), Ui.GLASS_LIGHT)
                    layoutParams = LinearLayout.LayoutParams(0, Ui.dp(this@MainActivity,56), 1f)
                        .apply { setMargins(0, 0, Ui.dp(this@MainActivity,8), Ui.dp(this@MainActivity,8)) }
                    setOnClickListener { playSong(song) }
                }
                val art = android.widget.ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,56), Ui.dp(this@MainActivity,56))
                    scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                    clipToOutline = true
                }
                loadArt(art, song.image)
                tile.addView(art)
                tile.addView(label(song.title, 14f, Color.WHITE, bold = true).apply {
                    maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
                    setPadding(Ui.dp(this@MainActivity,10), 0, Ui.dp(this@MainActivity,6), 0)
                })
                row.addView(tile)
            }
            if (pair.size == 1) row.addView(android.view.View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, Ui.dp(this@MainActivity,56), 1f)
            })
            jumpBack.addView(row)
        }
    }

    private fun populateRows(found: List<Song>) {
        if (!::songRows.isInitialized) return
        songRows.removeAllViews()
        val adapter = SongAdapter(found)
        found.indices.forEach { i ->
            val row = adapter.getView(i, null, songRows)
            row.setOnClickListener { playSong(found[i]) }
            songRows.addView(row)
        }
    }

    private fun loadSongs(query: String) {
        lastQuery = query
        status.text = "Loading…"
        if (::songRows.isInitialized && songRows.childCount == 0) {
            repeat(5) {
                songRows.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = Ui.dp(this@MainActivity, 56)
                    setPadding(Ui.dp(this@MainActivity,4), Ui.dp(this@MainActivity,6), Ui.dp(this@MainActivity,4), Ui.dp(this@MainActivity,6))
                    addView(android.view.View(this@MainActivity).apply {
                        background = Ui.glassCard(Ui.dp(this@MainActivity,6).toFloat(), Ui.GLASS_LIGHT)
                        layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,44), Ui.dp(this@MainActivity,44))
                    })
                    addView(android.view.View(this@MainActivity).apply {
                        background = Ui.glassCard(Ui.dp(this@MainActivity,6).toFloat(), Ui.GLASS)
                        layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,160), Ui.dp(this@MainActivity,14))
                            .apply { setMargins(Ui.dp(this@MainActivity,12), 0, 0, 0) }
                    })
                })
            }
        }
        io.execute {
            val result = runCatching {
                api.ensureGuestLogin()
                api.search(query)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { found ->
                    songs = found
                    populateShelf(found)
                    populateRows(found)
                    status.text = if (found.isEmpty())
                        "No songs found. Try another search." else ""
                }.onFailure {
                    if (::songRows.isInitialized) songRows.removeAllViews()
                    status.text = "Could not load songs. Tap here to retry."
                    status.setOnClickListener { loadSongs(lastQuery) }
                }
            }
        }
    }

    private inner class SongAdapter(private val items: List<Song>) : BaseAdapter() {
        override fun getCount() = items.size
        override fun getItem(position: Int) = items[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: android.view.View?, parent: ViewGroup): android.view.View {
            val song = items[position]
            val row = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = Ui.dp(this@MainActivity, 56)
                setPadding(Ui.dp(this@MainActivity,4), Ui.dp(this@MainActivity,6), Ui.dp(this@MainActivity,4), Ui.dp(this@MainActivity,6))
            }
            val art = android.widget.ImageView(this@MainActivity).apply {
                layoutParams = LinearLayout.LayoutParams(Ui.dp(this@MainActivity,44), Ui.dp(this@MainActivity,44))
                scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
                background = Ui.glassCard(Ui.dp(this@MainActivity,6).toFloat(), Ui.GLASS_LIGHT)
                clipToOutline = true
            }
            row.addView(art)
            val imageUrl = song.image
            if (!imageUrl.isNullOrBlank()) {
                val cached = artCache.get(imageUrl)
                if (cached != null) art.setImageBitmap(cached) else io.execute {
                    val bmp = runCatching {
                        val conn = java.net.URL(imageUrl).openConnection()
                        conn.connectTimeout = 5000; conn.readTimeout = 5000
                        decodeSampled(conn.getInputStream())
                    }.getOrNull()
                    if (bmp != null) {
                        artCache.put(imageUrl, bmp)
                        runOnUiThread { art.setImageBitmap(bmp) }
                    }
                }
            }
            val texts = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(Ui.dp(this@MainActivity,12), 0, 0, 0)
            }
            texts.addView(TextView(this@MainActivity).apply {
                text = song.title
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Color.WHITE)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            texts.addView(TextView(this@MainActivity).apply {
                text = song.artist
                textSize = 14f
                setTextColor(Color.parseColor("#9aa7b4"))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            row.addView(texts)
            return row
        }
    }

    private fun playSong(song: Song) {
        currentSong = song
        saveRecent(song)
        status.text = "Resolving ${song.title}…"
        io.execute {
            val url = runCatching { api.resolve(song) }.getOrNull()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (url == null) {
                    status.text = "This song could not be played right now."
                    return@runOnUiThread
                }
                val item = MediaItem.Builder()
                    .setUri(url)
                    .setMediaId(song.id)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(song.title)
                            .setArtist(song.artist)
                            .setAlbumTitle("EkSur")
                            .setArtworkUri(song.image?.let { android.net.Uri.parse(it) })
                            .build()
                    )
                    .build()
                ContextCompat.startForegroundService(
                    this, Intent(this, PlaybackService::class.java)
                )
                controller?.apply {
                    setMediaItem(item)
                    prepare()
                    play()
                }
                status.text = "Playing · Up Next = recommendations"
                queueRecommendations(song)
            }
        }
    }

    /** Up Next is recommendations only — no user queue (locked rule). */
    private fun queueRecommendations(seed: Song) {
        io.execute {
            val prefs = getSharedPreferences("eksur_taste", MODE_PRIVATE)
            val profile = `in`.eksur.core.TasteStore.decode(prefs.getString("profile", "") ?: "")
            val queries = `in`.eksur.core.Recommendations.queriesFor(
                profile,
                `in`.eksur.core.Track(seed.id, seed.title, listOf(seed.artist)),
                java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            )
            val candidates = queries.take(2).flatMap { q ->
                runCatching { api.search(q) }.getOrDefault(emptyList())
            }.filter { it.id != seed.id }.distinctBy { it.id }
            val ranked = `in`.eksur.core.TasteEngine.rank(
                profile,
                candidates.map { `in`.eksur.core.Track(it.id, it.title, listOf(it.artist)) },
                System.currentTimeMillis()
            )
            val byId = candidates.associateBy { it.id }
            val nextSongs = ranked.take(5).mapNotNull { byId[it.id] }
            val items = nextSongs.mapNotNull { next ->
                val nextUrl = runCatching { api.resolve(next) }.getOrNull() ?: return@mapNotNull null
                MediaItem.Builder()
                    .setUri(nextUrl)
                    .setMediaId(next.id)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(next.title)
                            .setArtist(next.artist)
                            .setAlbumTitle("EkSur")
                            .setArtworkUri(next.image?.let { android.net.Uri.parse(it) })
                            .build()
                    )
                    .build()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (items.isNotEmpty()) controller?.addMediaItems(items)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ticker.post(tick)
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        controllerFuture = MediaController.Builder(this, token).buildAsync().also { future ->
            future.addListener({
                controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                controller?.addListener(object : Player.Listener {
                    override fun onMediaItemTransition(item: MediaItem?, reason: Int) = refresh()
                    override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        status.text = "Playback error. Try another song."
                    }
                })
                refresh()
            }, MoreExecutors.directExecutor())
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            val c = controller
            if (c != null && c.duration > 0) {
                if (!seeking && ::seekBar.isInitialized)
                    seekBar.progress = (c.currentPosition * 1000 / c.duration).toInt()
                fun fmt(ms: Long) = "%d:%02d".format(ms / 60000, (ms / 1000) % 60)
                seekElapsed?.text = fmt(c.currentPosition.coerceAtLeast(0))
                seekTotal?.text = fmt(c.duration)
            }
            ticker.postDelayed(this, 1000)
        }
    }

    override fun onStop() {
        ticker.removeCallbacks(tick)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onStop()
    }

    private fun likeCurrent() {
        val meta = controller?.currentMediaItem?.mediaMetadata ?: return
        val title = meta.title?.toString() ?: return
        val prefs = getSharedPreferences("eksur_taste", MODE_PRIVATE)
        var profile = `in`.eksur.core.TasteStore.decode(prefs.getString("profile", "") ?: "")
        profile = `in`.eksur.core.TasteEngine.record(
            profile, `in`.eksur.core.Signal.LIKE,
            `in`.eksur.core.Track(
                id = controller?.currentMediaItem?.mediaId ?: title,
                title = title,
                artists = listOf(meta.artist?.toString() ?: "")
            ),
            System.currentTimeMillis()
        )
        prefs.edit().putString("profile", `in`.eksur.core.TasteStore.encode(profile)).apply()
        status.text = "Liked ♥ Recommendations will learn this."
        refreshLike()
    }

    private fun showLyrics() {
        val meta = controller?.currentMediaItem?.mediaMetadata
        val title = meta?.title?.toString()
        if (title == null) { status.text = "Play a song first."; return }
        status.text = "Loading lyrics…"
        io.execute {
            val text = runCatching {
                api.lyrics(title, meta.artist?.toString() ?: "")
            }.getOrNull()
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                val view = android.widget.ScrollView(this)
                val tv = TextView(this).apply {
                    this.text = text ?: "Lyrics not found for this song."
                    setTextColor(Color.WHITE); textSize = 17f
                    setPadding(Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,32), Ui.dp(this@MainActivity,24), Ui.dp(this@MainActivity,24))
                    setBackgroundColor(Color.parseColor("#05060f"))
                }
                view.addView(tv)
                view.setBackgroundColor(Color.parseColor("#05060f"))
                view.setOnClickListener { showHome() }
                setContentView(view)
                status.text = "Tap lyrics to go back"
            }
        }
    }

    private fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            ContextCompat.startForegroundService(
                this, Intent(this, PlaybackService::class.java)
            )
            c.play()
        }
    }

    private fun refreshLike() {
        if (!::likeButton.isInitialized) return
        val id = controller?.currentMediaItem?.mediaId
        val prefs = getSharedPreferences("eksur_taste", MODE_PRIVATE)
        val profile = `in`.eksur.core.TasteStore.decode(prefs.getString("profile", "") ?: "")
        val liked = id != null && (profile.trackScores[id] ?: 0.0) > 0
        likeButton.text = if (liked) "♥" else "♡"
    }

    private fun refresh() {
        refreshLike()
        val c = controller ?: return
        val meta = c.currentMediaItem?.mediaMetadata
        if (::nowPlaying.isInitialized) {
            nowPlaying.text = meta?.title?.toString() ?: "Nothing playing"
        }
        if (::miniArtist.isInitialized) {
            miniArtist.text = meta?.artist?.toString() ?: "Tap a song to play"
        }
        val artUrl = currentSong?.image ?: meta?.artworkUri?.toString()
        if (::miniArt.isInitialized && !artUrl.isNullOrBlank() && miniArt.tag != artUrl) {
            miniArt.tag = artUrl
            val cached = artCache.get(artUrl)
            if (cached != null) miniArt.setImageBitmap(cached) else io.execute {
                val bmp = runCatching {
                    val conn = java.net.URL(artUrl).openConnection()
                    conn.connectTimeout = 5000; conn.readTimeout = 5000
                    decodeSampled(conn.getInputStream())
                }.getOrNull()
                if (bmp != null) {
                    artCache.put(artUrl, bmp)
                    runOnUiThread { if (miniArt.tag == artUrl) miniArt.setImageBitmap(bmp) }
                }
            }
        }
        playPause.text = if (c.isPlaying) "❚❚" else "▶"
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1
            )
        }
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
}
