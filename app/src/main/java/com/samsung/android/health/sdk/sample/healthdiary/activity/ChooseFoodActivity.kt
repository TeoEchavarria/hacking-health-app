package com.samsung.android.health.sdk.sample.healthdiary.activity

import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.databinding.DataBindingUtil
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import dagger.hilt.android.AndroidEntryPoint
import com.samsung.android.health.sdk.sample.healthdiary.ChooseFoodActivityBinding
import com.samsung.android.health.sdk.sample.healthdiary.R
import com.samsung.android.health.sdk.sample.healthdiary.adapters.ChooseFoodAdapter
import com.samsung.android.health.sdk.sample.healthdiary.entries.FoodInfoTable
import com.samsung.android.health.sdk.sample.healthdiary.utils.getMealType
import com.samsung.android.health.sdk.sample.healthdiary.utils.getTime
import com.samsung.android.health.sdk.sample.healthdiary.utils.resolveException
import com.samsung.android.health.sdk.sample.healthdiary.utils.showErrorToast
import com.samsung.android.health.sdk.sample.healthdiary.utils.showToast
import com.samsung.android.health.sdk.sample.healthdiary.viewmodel.ChooseFoodViewModel
import com.samsung.android.sdk.health.data.request.DataType.NutritionType.MealType
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ChooseFoodActivity : AppCompatActivity() {

    private lateinit var binding: ChooseFoodActivityBinding
    private val chooseFoodViewModel: ChooseFoodViewModel by viewModels()
    private lateinit var chooseFoodAdapter: ChooseFoodAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        chooseFoodAdapter = ChooseFoodAdapter(chooseFoodViewModel)

        binding = DataBindingUtil
            .setContentView<ChooseFoodActivityBinding>(this, R.layout.choose_food)
            .apply {
                viewModel = chooseFoodViewModel
                chooseFoodList.layoutManager = LinearLayoutManager(this@ChooseFoodActivity)
                chooseFoodList.adapter = chooseFoodAdapter
            }

        setup(getMealType(intent), getTime(intent))
        setChooseFoodObserver()
    }

    override fun onStop() {
        super.onStop()
        chooseFoodViewModel.setDefaultValueToExceptionResponse()
    }

    private fun setup(mealType: MealType, time: String) {
        chooseFoodAdapter.updateList(mealType, FoodInfoTable.keys(), time)
    }

    private fun setChooseFoodObserver() {
        /** Show insert success response */
        chooseFoodViewModel.nutritionInsertResponse.observe(this) {
            showToast(this, "Data inserted")
            finish()
        }

        /** Show toast on exception occurrence **/
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                chooseFoodViewModel.exceptionResponse.collect { exception ->
                    if(exception.message != "Default"){
                        showErrorToast(this@ChooseFoodActivity, exception)
                        resolveException(exception, this@ChooseFoodActivity)
                    }
                }
            }
        }
    }
}
