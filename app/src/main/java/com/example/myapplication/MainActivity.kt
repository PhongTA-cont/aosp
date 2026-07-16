package com.example.myapplication

import android.graphics.Color
import android.os.Bundle
import android.os.IBinder
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors
import navis.calculator.ICalculator

class MainActivity : AppCompatActivity() {
    private val binderExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var calculator: ICalculator? = null

    private lateinit var serviceStatus: TextView
    private lateinit var firstOperand: EditText
    private lateinit var secondOperand: EditText
    private lateinit var result: TextView
    private lateinit var operationButtons: List<Button>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        serviceStatus = findViewById(R.id.serviceStatus)
        firstOperand = findViewById(R.id.firstOperand)
        secondOperand = findViewById(R.id.secondOperand)
        result = findViewById(R.id.result)
        operationButtons = listOf(
            findViewById(R.id.addButton),
            findViewById(R.id.subtractButton),
            findViewById(R.id.multiplyButton),
            findViewById(R.id.divideButton),
        )

        findViewById<Button>(R.id.retryButton).setOnClickListener {
            refreshServiceStatus()
        }

        operationButtons[OP_ADD].setOnClickListener { calculate(OP_ADD) }
        operationButtons[OP_SUBTRACT].setOnClickListener { calculate(OP_SUBTRACT) }
        operationButtons[OP_MULTIPLY].setOnClickListener { calculate(OP_MULTIPLY) }
        operationButtons[OP_DIVIDE].setOnClickListener { calculate(OP_DIVIDE) }

        refreshServiceStatus()
    }

    override fun onDestroy() {
        calculator = null
        binderExecutor.shutdownNow()
        super.onDestroy()
    }

    private fun refreshServiceStatus() {
        setButtonsEnabled(false)
        serviceStatus.setText(R.string.service_checking)
        serviceStatus.setTextColor(Color.DKGRAY)

        binderExecutor.execute {
            val connectedCalculator = nativeGetService()
                ?.let(ICalculator.Stub::asInterface)

            val connected = try {
                connectedCalculator?.init()
                connectedCalculator != null
            } catch (_: Exception) {
                false
            }
            calculator = if (connected) connectedCalculator else null

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                updateConnectionUi(connected)
            }
        }
    }

    private fun calculate(operation: Int) {
        val x = firstOperand.text.toString().trim().toDoubleOrNull()
        val y = secondOperand.text.toString().trim().toDoubleOrNull()

        if (x == null || y == null || !x.isFinite() || !y.isFinite()) {
            result.setText(R.string.invalid_number)
            return
        }

        val service = calculator
        if (service == null) {
            result.setText(R.string.service_unavailable)
            refreshServiceStatus()
            return
        }

        setButtonsEnabled(false)
        result.setText(R.string.calculating)

        binderExecutor.execute {
            val response = try {
                val value = when (operation) {
                    OP_ADD -> service.add(x, y)
                    OP_SUBTRACT -> service.sub(x, y)
                    OP_MULTIPLY -> service.mul(x, y)
                    OP_DIVIDE -> service.div(x, y)
                    else -> error("Phép tính không hợp lệ")
                }
                value.toString()
            } catch (error: Exception) {
                calculator = null
                getString(R.string.service_error, error.message ?: error.javaClass.simpleName)
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.text = response
                updateConnectionUi(calculator != null)
            }
        }
    }

    private fun updateConnectionUi(connected: Boolean) {
        setButtonsEnabled(connected)
        serviceStatus.setText(
            if (connected) R.string.service_connected else R.string.service_unavailable,
        )
        serviceStatus.setTextColor(
            getColor(if (connected) R.color.status_connected else R.color.status_error),
        )
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        operationButtons.forEach { it.isEnabled = enabled }
    }

    private external fun nativeGetService(): IBinder?

    companion object {
        private const val OP_ADD = 0
        private const val OP_SUBTRACT = 1
        private const val OP_MULTIPLY = 2
        private const val OP_DIVIDE = 3

        init {
            System.loadLibrary("navis_calculator_client")
        }
    }
}
