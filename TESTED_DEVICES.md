# Tested devices

These results were reported from real devices. Support may change with firmware, carrier configuration, or modem version.

## What each backend can do

| Backend           | Needs root | Band | ARFCN | RAT | PCI |
| ----------------- | :--------: | :--: | :---: | :-: | :-: |
| Android radio HAL |     No     |  ✅  |  ✅   | ✅  | ❌  |
| MediaTek AT       | Sometimes  |  ✅  |  ✅   | ✅  | ✅  |
| Qualcomm QMI      |    Yes     |  ✅  |  ✅   | ✅  | ✅  |

Without root, bunnylock runs through Shizuku. Some MediaTek phones allow AT commands that way, others need root.

## Devices

✅ works, ❌ doesn't work, - not tested.

| Device                        | Android | Access  | Backend           | Band | ARFCN | RAT | PCI | Notes                                                                                                     |
| ----------------------------- | :-----: | ------- | ----------------- | :--: | :---: | :-: | :-: | --------------------------------------------------------------------------------------------------------- |
| Google Pixel 6 Pro            |   17    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Google Pixel 10               |   17    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Google Pixel 10 Pro XL        |   17    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Motorola G54 5G               |   15    | Shizuku | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  | Stock ROM                                                                                                 |
| Motorola Moto E22             |   13    | Shizuku | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  | Stock ROM                                                                                                 |
| OnePlus 13                    |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| OnePlus Nord CE5              |   16    | Shizuku | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  | Stock ROM                                                                                                 |
| Oppo A74 5G                   |   13    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Oppo Find X9 Pro              |   16    | Shizuku | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  | Stock ROM                                                                                                 |
| Oppo Reno 5 5G                |   13    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Oppo Reno 13                  |   16    | Shizuku | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  | Stock ROM                                                                                                 |
| Realme 8 Pro                  |   13    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Realme C30                    |   11    | Shizuku | Android radio HAL |  ❌  |  ❌   | ✅  | ❌  |                                                                                                           |
| Realme C53                    |   14    | Shizuku | Android radio HAL |  ❌  |  ❌   | ✅  | ❌  |                                                                                                           |
| Realme GT8 Pro                |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Redmi Note 10                 |   14    | Root    | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  | Custom ROM                                                                                                |
| Redmi Note 12 4G              |   15    | Root    | Qualcomm QMI      |  ✅  |  ✅   | ✅  | ✅  |                                                                                                           |
| Samsung Galaxy A06 4G         |   16    | Shizuku | Android radio HAL |  ❌  |  ❌   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy A16 4G         | 16, 17  | Shizuku | Android radio HAL |  ❌  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy A33            |   15    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy A36            | 16, 17  | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy A37            |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy A50            |   11    | Shizuku | Android radio HAL |  ❌  |  ❌   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy A52            |   14    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy A52s           |   14    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy A57            |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy M11            |   12    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy M23            |   15    | Root    | Qualcomm QMI      |  ✅  |  ✅   | ✅  | ✅  |                                                                                                           |
| Samsung Galaxy M23            |   15    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  | 2G/5G only doesn't work on SIM1                                                                           |
| Samsung Galaxy M35            |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy S21            |   15    | Shizuku | Android radio HAL |  ❌  |  ❌   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy S21 Ultra      |   15    | Shizuku | Android radio HAL |  ❌  |  ❌   | ✅  | ❌  | Modem ignores everything except RAT                                                                       |
| Samsung Galaxy S22 Ultra      |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy S23+           |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy S23 Ultra      |   16    | Root    | Qualcomm QMI      |  ✅  |  ✅   | ✅  | ✅  |                                                                                                           |
| Samsung Galaxy S24            | 16, 17  | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy S25            |   17    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy S25+           |   15    | Root    | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  | Can't be locked to GSM1800                                                                                |
| Samsung Galaxy S25 Ultra      |   16    | Root    | Qualcomm QMI      |  ✅  |  ✅   | ✅  | ✅  |                                                                                                           |
| Samsung Galaxy S26 Ultra      |   17    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy Z Fold 8 Ultra |   17    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy Tab A9+ 5G     |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Samsung Galaxy Tab S10+ 5G    |   16    | Shizuku | Android radio HAL |  ❌  |  ❌   | ✅  | ❌  | Modem ignores everything except RAT                                                                       |
| Sony Xperia 1 V               |   15    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Sony Xperia 1 VII             |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Ulefone Note 6T               |   12    | Shizuku | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  |                                                                                                           |
| Xiaomi 14                     |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Xiaomi 14T                    |   16    | Shizuku | MediaTek AT       |  ✅  |  ❌   | ✅  | ❌  | Modem throws "GENERAL_FAILURE" on Channel Lock cmd. Radio HAL ignores every setting                       |
| Xiaomi Redmi K80 Ultra        |   17    | Shizuku | MediaTek AT       |  ✅  |  ✅   |  -  | ❌  | Cell lock not available                                                                                   |
| Xiaomi Redmi Note 10 5G       |   13    | Shizuku | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  | Stock ROM                                                                                                 |
| Xiaomi Redmi Note 11          |   13    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Xiaomi Redmi Note 13 5G       |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  | Stock ROM                                                                                                 |
| Xiaomi POCO F5 5G             |   17    | Root    | Qualcomm QMI      |  ✅  |  ✅   | ✅  | ✅  | Custom ROM                                                                                                |
| Xiaomi POCO X3 PRO            |   16    | Root    | Qualcomm QMI      |  ✅  |  ✅   | ✅  | ✅  | Custom ROM                                                                                                |
| Xiaomi POCO X6 5G             |   16    | Shizuku | Android radio HAL |  ✅  |  ✅   | ✅  | ❌  |                                                                                                           |
| Xiaomi POCO X7 PRO            |   16    | Shizuku | MediaTek AT       |  ✅  |  ✅   | ✅  | ❌  | Modem throws "GENERAL_FAILURE" on Channel Lock cmd. Radio HAL has working ARFCN and it's used as fallback |
| Xiaomi Redmi 13C 5G           |   15    | Root    | MediaTek AT       |  ✅  |  ✅   | ✅  | ✅  | Stock ROM                                                                                                 |

## Reporting a device

If you test another phone, include:

- the model and Android version
- the access method (root or Shizuku)
- the selected backend
- the features you actually tried, and whether each one worked
