package com.autogame.installer

import android.os.Bundle
import android.content.Intent
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.autogame.installer.databinding.ActivityMainBinding
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var installManager: InstallManager
    private lateinit var adapter: QueueAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.alpha = 0f
        binding.root.translationY = 14f
        binding.root.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(420L)
            .start()

        setSupportActionBar(binding.toolbar)

        installManager = InstallManager(applicationContext)

        adapter = QueueAdapter(
            onRemove = { id ->
                installManager.queue.remove(id)
            },
            onRetry = { id ->
                installManager.retry(id)
            }
        )

        binding.rvQueue.layoutManager = LinearLayoutManager(this)
        binding.rvQueue.adapter = adapter

        setupListeners()
        observeState()
        checkAccessibility()
    }

    override fun onResume() {
        super.onResume()
        checkAccessibility()
    }

    private fun setupListeners() {
        binding.btnAddLink.setOnClickListener {
            val text = binding.etLink.text?.toString()?.trim().orEmpty()
            if (text.isEmpty()) {
                binding.tilLink.error = getString(R.string.invalid_link)
                return@setOnClickListener
            }

            // Accept one link per line (or space-separated) and preserve paste order.
            val links = text.split(Regex("\\s+")).filter { it.isNotBlank() }
            var addedCount = 0
            var duplicateCount = 0
            var invalidCount = 0
            links.forEach { link ->
                val item = InstallItem.fromUrl(link)
                if (item == null) {
                    invalidCount++
                } else if (installManager.queue.add(item)) {
                    addedCount++
                } else {
                    duplicateCount++
                }
            }

            binding.tilLink.error = if (addedCount == 0 && invalidCount > 0) {
                getString(R.string.invalid_link)
            } else null
            if (addedCount > 0) binding.etLink.text?.clear()
            val message = buildString {
                if (addedCount > 0) append("Agregados: $addedCount. ")
                if (duplicateCount > 0) append("Duplicados: $duplicateCount. ")
                if (invalidCount > 0) append("Inválidos: $invalidCount.")
            }.trim()
            Toast.makeText(this, message.ifBlank { getString(R.string.invalid_link) }, Toast.LENGTH_LONG).show()
        }

        binding.btnStart.setOnClickListener {
            if (!installManager.isAccessibilityServiceEnabled()) {
                Snackbar.make(
                    binding.root,
                    R.string.accessibility_required,
                    Snackbar.LENGTH_LONG
                ).setAction(R.string.enable_accessibility) {
                    installManager.openAccessibilitySettings()
                }.show()
                return@setOnClickListener
            }
            if (installManager.queue.isEmpty()) {
                Toast.makeText(this, R.string.queue_empty, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            ContextCompat.startForegroundService(
                this,
                Intent(this, QueueKeepAliveService::class.java)
            )
            installManager.start()
        }

        binding.btnPause.setOnClickListener {
            installManager.pause()
        }

        binding.btnResume.setOnClickListener {
            installManager.resume()
        }

        binding.btnCancel.setOnClickListener {
            installManager.cancel()
        }

        binding.btnClearList.setOnClickListener {
            if (installManager.queueState.value == InstallManager.QueueState.RUNNING ||
                installManager.queueState.value == InstallManager.QueueState.PAUSED
            ) {
                Toast.makeText(this, "Cancela la cola antes de limpiar", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            installManager.queue.clear()
            installManager.queue.clearHistory()
        }

        binding.btnEnableAccessibility.setOnClickListener {
            installManager.openAccessibilitySettings()
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            installManager.queue.state.collectLatest { items ->
                adapter.submitList(items)
                binding.tvEmptyQueue.visibility =
                    if (items.isEmpty()) View.VISIBLE else View.GONE
                updateProgress(items)
            }
        }

        lifecycleScope.launch {
            installManager.queue.history.collectLatest { entries ->
                if (entries.isEmpty()) {
                    binding.tvHistory.text = getString(R.string.no_history)
                } else {
                    binding.tvHistory.text = entries.joinToString("\n")
                }
            }
        }

        lifecycleScope.launch {
            installManager.queueState.collectLatest { state ->
                updateButtons(state)
                if (state == InstallManager.QueueState.IDLE ||
                    state == InstallManager.QueueState.CANCELLED
                ) {
                    stopService(Intent(this@MainActivity, QueueKeepAliveService::class.java))
                }
            }
        }
    }

    private fun updateButtons(state: InstallManager.QueueState) {
        when (state) {
            InstallManager.QueueState.IDLE -> {
                binding.btnStart.isEnabled = true
                binding.btnPause.isEnabled = false
                binding.btnResume.isEnabled = false
                binding.btnCancel.isEnabled = false
                binding.cardProgress.visibility = View.GONE
            }
            InstallManager.QueueState.RUNNING -> {
                binding.btnStart.isEnabled = false
                binding.btnPause.isEnabled = true
                binding.btnResume.isEnabled = false
                binding.btnCancel.isEnabled = true
                binding.cardProgress.visibility = View.VISIBLE
            }
            InstallManager.QueueState.PAUSED -> {
                binding.btnStart.isEnabled = false
                binding.btnPause.isEnabled = false
                binding.btnResume.isEnabled = true
                binding.btnCancel.isEnabled = true
                binding.cardProgress.visibility = View.VISIBLE
            }
            InstallManager.QueueState.CANCELLED -> {
                binding.btnStart.isEnabled = true
                binding.btnPause.isEnabled = false
                binding.btnResume.isEnabled = false
                binding.btnCancel.isEnabled = false
                binding.cardProgress.visibility = View.GONE
            }
        }
    }

    private fun updateProgress(items: List<InstallItem>) {
        if (items.isEmpty()) {
            binding.cardProgress.visibility = View.GONE
            return
        }
        val total = items.size
        val done = items.count {
            it.status == InstallStatus.INSTALLED ||
                it.status == InstallStatus.ERROR ||
                it.status == InstallStatus.CANCELLED
        }
        binding.tvProgressLabel.text = "Progreso: $done / $total"
        binding.progressBar.max = total
        binding.progressBar.progress = done
    }

    private fun checkAccessibility() {
        val enabled = installManager.isAccessibilityServiceEnabled()
        binding.cardAccessibility.visibility = if (enabled) View.GONE else View.VISIBLE
    }
}
