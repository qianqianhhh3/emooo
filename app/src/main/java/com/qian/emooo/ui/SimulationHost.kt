package com.qian.emooo.ui

import androidx.compose.runtime.Composable
import com.qian.emooo.data.AppStore
import com.qian.emooo.model.Simulation
import com.qian.emooo.sim.AssemblySimulation
import com.qian.emooo.sim.CircuitSimulation
import com.qian.emooo.sim.FormSimulation
import com.qian.emooo.sim.LabSimulation
import com.qian.emooo.sim.PythonSimulation
import com.qian.emooo.sim.TopologySimulation

@Composable
fun SimulationHost(sim: Simulation, store: AppStore, onResult: (Double, String) -> Unit) {
    when (sim.engine) {
        "circuit" -> CircuitSimulation(sim, store, onResult)
        "python" -> PythonSimulation(sim, onResult)
        "topology" -> TopologySimulation(sim, store, onResult)
        "assembly3d" -> AssemblySimulation(sim, store, onResult)
        "form" -> FormSimulation(sim, onResult)
        "lab" -> LabSimulation(sim, store, onResult)
        else -> AppText("不支持的仿真引擎：${sim.engine}")
    }
}
