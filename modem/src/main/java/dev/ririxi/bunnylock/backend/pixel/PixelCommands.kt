package dev.ririxi.bunnylock.backend.pixel

import dev.ririxi.bunnylock.root.Commands

internal val pixelCommands: Commands =
    mapOf(
        "pixel.state" to { Pixel.state(it.sim) },
        "pixel.setLte" to { Pixel.setLte(it.sim, it.ints("bands")) },
        "pixel.setNr" to { Pixel.setNr(it.sim, it.ints("bands")) },
        "pixel.setNrMode" to { Pixel.setNrMode(it.sim, it.json.getString("value")) },
        "pixel.cellLock" to { Pixel.cellLock() },
        "pixel.setCellLock" to {
            Pixel.setCellLock(
                lteEarfcns = it.ints("earfcns"),
                ltePci = it.intOrNull("ltePci"),
                nrArfcn = it.intOrNull("arfcn"),
                nrPci = it.intOrNull("nrPci"),
            )
        },
    )
