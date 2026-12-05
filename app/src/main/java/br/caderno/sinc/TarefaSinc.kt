package br.caderno.sinc

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Tenta de novo mais tarde quando o PC não respondeu (fora de casa, PC desligado): roda quando
 * houver Wi-Fi (rede sem cobrança), com espera crescente entre as tentativas, mesmo com o app
 * fechado.
 */
class TarefaSinc : JobService() {
    @Volatile private var thread: Thread? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val disp = getSharedPreferences("caderno", MODE_PRIVATE).getLong("disp", 0L)
        if (disp == 0L) return false
        thread = Thread({
            val ok = try {
                MotorSinc.sincronizar(applicationContext, disp).get()
            } catch (e: InterruptedException) {
                return@Thread
            } catch (e: Exception) {
                false
            }
            jobFinished(params, !ok)
        }, "tarefa-sinc").also { it.start() }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        thread?.interrupt()
        return true
    }

    companion object {
        private const val ID = 5501

        fun agendar(context: Context) {
            val info = JobInfo.Builder(ID, ComponentName(context, TarefaSinc::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setBackoffCriteria(60_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(false)
                .build()
            context.getSystemService(JobScheduler::class.java)?.schedule(info)
        }

        fun cancelar(context: Context) {
            context.getSystemService(JobScheduler::class.java)?.cancel(ID)
        }
    }
}
