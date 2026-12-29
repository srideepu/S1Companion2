    private fun connect() {
        screen("Connect to Scooter")
        add(text(
            "1. Turn on your phone's Personal Hotspot.\n" +
            "2. On the scooter screen, go to Settings > Wi-Fi and " +
            "connect it to your hotspot.\n" +
            "3. Keep the scooter screen awake, then tap Auto-Scan below.",
            15f, Color.LTGRAY
        ))

        val own = Scooter.ownAddress()
        add(text(
            if (own != null) "Your hotspot address: $own" else "Turn on your hotspot first",
            13f, if (own != null) Color.parseColor("#4CAF50") else Color.parseColor("#FF5252")
        ))

        val resultText = text("Not scanned yet", 14f, Color.LTGRAY)

        add(tile("🔍 Auto-Scan Network") {
            val base = own?.substringBeforeLast(".")
            if (base == null) {
                toast("Turn on your hotspot first")
                return@tile
            }
            resultText.text = "Scanning... 0 / 254"
            Thread {
                val found = Scooter.scanSubnet(base) { done, total ->
                    main.post { resultText.text = "Scanning... $done / $total" }
                }
                main.post {
                    if (found.isNotEmpty()) {
                        val address = found.first().address
                        ScooterLink.connected = true
                        ScooterLink.address = address
                        prefs.edit().putString("scooter_address", address).apply()
                        resultText.text = "Found: $address" +
                            if (found.size > 1) " (+${found.size - 1} more)" else ""
                        resultText.setTextColor(Color.parseColor("#4CAF50"))
                    } else {
                        ScooterLink.connected = false
                        resultText.text = "Nothing found. Check the scooter is on your " +
                            "hotspot and its screen is awake, then try again."
                        resultText.setTextColor(Color.parseColor("#FF5252"))
                    }
                }
            }.start()
        }, dp(60))
        add(resultText)

        add(text("Or enter the address manually:", 13f, Color.LTGRAY))
        val input = EditText(this)
        input.hint = "Scooter IP or address"
        input.setText(prefs.getString("scooter_address", ""))
        input.setSingleLine()
        add(input)
        add(tile("Test This Address") {
            val address = input.text.toString().trim()
            if (address.isEmpty()) { toast("Type an address first"); return@tile }
            resultText.text = "Testing..."
            Thread {
                val result = Scooter.check(address)
                main.post {
                    ScooterLink.connected = result.reachable
                    if (result.reachable) {
                        ScooterLink.address = address
                        prefs.edit().putString("scooter_address", address).apply()
                        resultText.text = "Connected"
                        resultText.setTextColor(Color.parseColor("#4CAF50"))
                    } else {
                        resultText.text = "Not found at that address"
                        resultText.setTextColor(Color.parseColor("#FF5252"))
                    }
                }
            }.start()
        }, dp(55))

        add(text(
            "Early feature: this only checks whether the scooter's screen " +
            "answers. It does not yet read battery, speed or range from it.",
            12f, Color.GRAY
        ))
    }
