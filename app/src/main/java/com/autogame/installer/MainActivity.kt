package com.autogame.installer

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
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
            val item = InstallItem.fromUrl(text)
            if (item == null) {
                binding.tilLink.error = getString(R.string.invalid_link)
                Toast.makeText(this, R.string.invalid_link, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.tilLink.error = null
            val added = installManager.queue.add(item)
            if (added) {
                binding.etLink.text?.clear()
                Toast.makeText(this, R.string.link_added, Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, R.string.already_in_queue, Toast.LENGTH_SHORT).show()
            }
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
