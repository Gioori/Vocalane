package io.github.vocalane.whatsapp

import io.github.vocalane.R
import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.content.IntentCompat

/**
 * Invisible activity that wakes the phone, removes the lock screen when Smart Lock allows it
 * (no PIN needed), then opens WhatsApp. If a PIN is needed it gives up and reports it.
 * The accessibility service locks the phone again once the voice note is sent.
 */
class UnlockAndSendActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val jobId = intent.getLongExtra(EXTRA_JOB, -1)
        val target = IntentCompat.getParcelableExtra(intent, EXTRA_TARGET, Intent::class.java)
        if (target == null) {
            finish()
            return
        }
        val keyguard = getSystemService(KeyguardManager::class.java)
        when {
            !keyguard.isKeyguardLocked -> open(jobId, target)
            keyguard.isDeviceLocked -> {
                SendCoordinator.fail(jobId, getString(R.string.send_pin_locked))
                finish()
            }
            else -> {
                SendCoordinator.markUnlocked(jobId)
                keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = open(jobId, target)
                    override fun onDismissError() = giveUp(jobId)
                    override fun onDismissCancelled() = giveUp(jobId)
                })
            }
        }
    }

    private fun open(jobId: Long, target: Intent) {
        if (SendCoordinator.job?.id != jobId) return finish() // stopped while unlocking
        try {
            startActivity(target)
        } catch (_: ActivityNotFoundException) {
            SendCoordinator.fail(jobId, getString(R.string.whatsapp_missing))
        } catch (_: RuntimeException) {
            SendCoordinator.fail(jobId, getString(R.string.whatsapp_blocked))
        }
        finish()
    }

    private fun giveUp(jobId: Long) {
        SendCoordinator.fail(jobId, getString(R.string.unlock_failed))
        finish()
    }

    companion object {
        private const val EXTRA_JOB = "job"
        private const val EXTRA_TARGET = "target"

        fun intent(context: Context, jobId: Long, target: Intent): Intent =
            Intent(context, UnlockAndSendActivity::class.java)
                .putExtra(EXTRA_JOB, jobId)
                .putExtra(EXTRA_TARGET, target)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
