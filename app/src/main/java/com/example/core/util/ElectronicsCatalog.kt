package com.example.core.util

data class ProductCategoryOption(
    val key: String,
    val labelEn: String,
    val labelBn: String
) {
    fun label(lang: String): String = if (lang == "bn") labelBn else labelEn
}

data class BrandCatalogEntry(
    val company: String,
    val categories: List<String>,
    val modelsByCategory: Map<String, List<String>>
) {
    fun allModels(): List<String> = modelsByCategory.values.flatten().distinct()

    fun modelsFor(categoryKey: String): List<String> {
        if (categoryKey.isBlank() || categoryKey == "All" || categoryKey == "Other") return allModels()
        return modelsByCategory[categoryKey]?.takeIf { it.isNotEmpty() } ?: allModels()
    }
}

object ElectronicsCatalog {
    val categories = listOf(
        ProductCategoryOption("Mobile", "Mobile", "মোবাইল"),
        ProductCategoryOption("Laptop", "Laptop", "ল্যাপটপ"),
        ProductCategoryOption("Monitor", "Monitor", "মনিটর"),
        ProductCategoryOption("TV", "TV", "টিভি"),
        ProductCategoryOption("Headphone", "Headphone", "হেডফোন"),
        ProductCategoryOption("Charger", "Charger", "চার্জার"),
        ProductCategoryOption("Smartwatch", "Smartwatch", "স্মার্টওয়াচ"),
        ProductCategoryOption("Accessory", "Accessories", "এক্সেসরিজ"),
        ProductCategoryOption("Other", "Other", "অন্যান্য")
    )

    val brands = listOf(
        BrandCatalogEntry(
            company = "Walton",
            categories = listOf("Mobile", "Laptop", "Monitor", "TV", "Charger", "Accessory"),
            modelsByCategory = mapOf(
                "Mobile" to listOf("Walton NEXG N73", "Walton NEXG N70", "Walton NEXG N25", "Walton Primo ZX4", "Walton Primo RM4", "Walton Orbit Y21"),
                "Laptop" to listOf("Walton Tamarind EX10 Pro", "Walton Prelude N50", "Walton Karonda GX14", "Walton Passion BX5"),
                "Monitor" to listOf("Walton CiNEMA 24\" IPS FHD", "Walton ACC 22\" Borderless", "Walton ACC 27\" Gaming 165Hz"),
                "TV" to listOf("Walton W43D210 43\" Google TV", "Walton W32D120 32\" HD LED", "Walton W55U230 55\" 4K QLED", "Walton W50U120 50\" 4K Smart"),
                "Charger" to listOf("Walton 20W PD Adapter", "Walton 18W Fast Charger"),
                "Accessory" to listOf("Walton Wireless Mouse", "Walton Mechanical Keyboard", "Walton 1200VA UPS")
            )
        ),
        BrandCatalogEntry(
            company = "Samsung",
            categories = listOf("Mobile", "Laptop", "Monitor", "TV", "Headphone", "Charger", "Smartwatch"),
            modelsByCategory = mapOf(
                "Mobile" to listOf(
                    "Galaxy S24 Ultra", "Galaxy S24+", "Galaxy S24", "Galaxy S23 FE",
                    "Galaxy A55 5G", "Galaxy A35 5G", "Galaxy A25 5G", "Galaxy A15",
                    "Galaxy A05s", "Galaxy M34 5G", "Galaxy F54 5G", "Galaxy Z Fold6", "Galaxy Z Flip6"
                ),
                "Laptop" to listOf("Galaxy Book4 Pro", "Galaxy Book4", "Galaxy Book3 360"),
                "Monitor" to listOf(
                    "Samsung Odyssey G3 24\" 144Hz", "Samsung Odyssey G5 27\" QHD",
                    "Samsung Essential S3 22\" IPS", "Samsung Smart Monitor M7 32\" 4K"
                ),
                "TV" to listOf(
                    "Samsung 43\" Crystal 4K UHD DU7000", "Samsung 55\" QLED 4K Q60D",
                    "Samsung 32\" HD T4300 Smart TV", "Samsung 65\" Neo QLED 4K"
                ),
                "Headphone" to listOf("Galaxy Buds3 Pro", "Galaxy Buds2 Pro", "Galaxy Buds FE"),
                "Charger" to listOf("Samsung 25W Super Fast USB-C", "Samsung 45W PD Adapter", "Samsung 15W Adapter"),
                "Smartwatch" to listOf("Galaxy Watch7", "Galaxy Watch6 Classic", "Galaxy Fit3")
            )
        ),
        BrandCatalogEntry(
            company = "LG",
            categories = listOf("Monitor", "TV"),
            modelsByCategory = mapOf(
                "Monitor" to listOf("LG 24MR400 24\" IPS 100Hz", "LG UltraGear 24GN65R 144Hz", "LG 27UP650 27\" 4K UHD", "LG 22MK600M 22\" IPS"),
                "TV" to listOf("LG 43\" UR7500 4K WebOS", "LG 55\" QNED80 4K Smart", "LG 55\" C4 OLED Evo", "LG 32\" LQ636 Smart LED")
            )
        ),
        BrandCatalogEntry(
            company = "Minister",
            categories = listOf("TV"),
            modelsByCategory = mapOf(
                "TV" to listOf("Minister 32\" Deluxe Smart LED", "Minister 43\" 4K Android TV", "Minister 50\" Voice Control 4K")
            )
        ),
        BrandCatalogEntry(
            company = "Singer",
            categories = listOf("TV"),
            modelsByCategory = mapOf(
                "TV" to listOf("Singer 32\" Frameless Android TV", "Singer 43\" 4K Google TV", "Singer 55\" UHD Smart TV")
            )
        ),
        BrandCatalogEntry(
            company = "Vision",
            categories = listOf("Monitor", "TV"),
            modelsByCategory = mapOf(
                "Monitor" to listOf("Vision 22\" FHD IPS Monitor", "Vision 24\" Frameless Monitor"),
                "TV" to listOf("Vision 32\" G1 Google TV", "Vision 43\" 4K QLED TV", "Vision 55\" Android 4K")
            )
        ),
        BrandCatalogEntry(
            company = "Haier",
            categories = listOf("TV"),
            modelsByCategory = mapOf(
                "TV" to listOf("Haier 43\" K800G Google TV", "Haier 55\" S800QT QLED", "Haier 32\" Smart LED")
            )
        ),
        BrandCatalogEntry(
            company = "Marcel",
            categories = listOf("TV"),
            modelsByCategory = mapOf(
                "TV" to listOf("Marcel 32\" Smart LED", "Marcel 43\" FHD Android TV")
            )
        ),
        BrandCatalogEntry(
            company = "Jamuna",
            categories = listOf("TV"),
            modelsByCategory = mapOf(
                "TV" to listOf("Jamuna 32\" Android TV", "Jamuna 43\" 4K Smart TV")
            )
        ),
        BrandCatalogEntry(
            company = "Xiaomi",
            categories = listOf("Mobile", "Laptop", "Monitor", "TV", "Headphone", "Charger", "Smartwatch"),
            modelsByCategory = mapOf(
                "Mobile" to listOf(
                    "Xiaomi 14 Ultra", "Xiaomi 14", "Redmi Note 13 Pro+", "Redmi Note 13 Pro",
                    "Redmi Note 13", "Redmi 13C", "Redmi 12", "Redmi A3", "Poco X6 Pro", "Poco M6 Pro"
                ),
                "Laptop" to listOf("Xiaomi Book Pro 14", "RedmiBook 15"),
                "Monitor" to listOf("Xiaomi Monitor A22i 22\" FHD", "Xiaomi Monitor A27i 27\" 100Hz", "Xiaomi Curved Gaming Monitor G34WQi"),
                "TV" to listOf("Xiaomi TV A Pro 43\" 4K", "Xiaomi TV A 32\" Google TV", "Xiaomi TV A Pro 55\" 4K"),
                "Headphone" to listOf("Redmi Buds 5 Pro", "Redmi Buds 5", "Xiaomi Buds 4"),
                "Charger" to listOf("Xiaomi 33W Turbo Charger", "Xiaomi 67W HyperCharge", "Xiaomi 120W HyperCharge"),
                "Smartwatch" to listOf("Redmi Watch 4", "Xiaomi Smart Band 8")
            )
        ),
        BrandCatalogEntry(
            company = "Apple",
            categories = listOf("Mobile", "Laptop", "Headphone", "Charger", "Smartwatch"),
            modelsByCategory = mapOf(
                "Mobile" to listOf(
                    "iPhone 16 Pro Max", "iPhone 16 Pro", "iPhone 16 Plus", "iPhone 16",
                    "iPhone 15 Pro Max", "iPhone 15 Pro", "iPhone 15", "iPhone 14", "iPhone 13"
                ),
                "Laptop" to listOf(
                    "MacBook Air 13\" M3", "MacBook Air 15\" M3", "MacBook Air M2",
                    "MacBook Pro 14\" M3", "MacBook Pro 16\" M3 Max"
                ),
                "Headphone" to listOf("AirPods Pro (2nd Gen)", "AirPods 4", "AirPods Max"),
                "Charger" to listOf("Apple 20W USB-C Adapter", "Apple MagSafe Charger", "Apple 35W Dual USB-C"),
                "Smartwatch" to listOf("Apple Watch Series 10", "Apple Watch Ultra 2", "Apple Watch SE")
            )
        ),
        BrandCatalogEntry(
            company = "Realme",
            categories = listOf("Mobile", "Headphone", "Charger", "Smartwatch"),
            modelsByCategory = mapOf(
                "Mobile" to listOf(
                    "Realme 12 Pro+", "Realme 12 5G", "Realme C67", "Realme C65",
                    "Realme C55", "Realme C53", "Realme Narzo 70 Pro", "Realme GT 6T"
                ),
                "Headphone" to listOf("Realme Buds Air 5 Pro", "Realme Buds T300", "Realme Buds Wireless 3"),
                "Charger" to listOf("Realme 33W SuperVOOC", "Realme 45W Fast Charger", "Realme 67W SuperVOOC"),
                "Smartwatch" to listOf("Realme Watch 3 Pro", "Realme Watch S")
            )
        ),
        BrandCatalogEntry(
            company = "Oppo",
            categories = listOf("Mobile", "Headphone", "Charger"),
            modelsByCategory = mapOf(
                "Mobile" to listOf("Oppo Reno 12", "Oppo Reno 11 F", "Oppo F25 Pro", "Oppo A79 5G", "Oppo A60", "Oppo A38", "Oppo A18"),
                "Headphone" to listOf("Oppo Enco Air3 Pro", "Oppo Enco Buds2"),
                "Charger" to listOf("Oppo 45W SuperVOOC", "Oppo 67W SuperVOOC", "Oppo 80W SuperVOOC")
            )
        ),
        BrandCatalogEntry(
            company = "Vivo",
            categories = listOf("Mobile", "Headphone", "Charger"),
            modelsByCategory = mapOf(
                "Mobile" to listOf("Vivo V30 Pro", "Vivo V30", "Vivo Y100", "Vivo Y36", "Vivo Y28", "Vivo Y18", "Vivo Y17s"),
                "Headphone" to listOf("Vivo TWS 3e", "Vivo TWS Air2"),
                "Charger" to listOf("Vivo 44W FlashCharge", "Vivo 80W FlashCharge")
            )
        ),
        BrandCatalogEntry(
            company = "OnePlus",
            categories = listOf("Mobile", "Headphone", "Charger", "Smartwatch"),
            modelsByCategory = mapOf(
                "Mobile" to listOf("OnePlus 12", "OnePlus 12R", "OnePlus Nord 4", "OnePlus Nord CE 4", "OnePlus Nord CE 3 Lite"),
                "Headphone" to listOf("OnePlus Buds 3", "OnePlus Nord Buds 2", "OnePlus Bullets Wireless Z2"),
                "Charger" to listOf("OnePlus 80W SuperVOOC", "OnePlus 100W SuperVOOC"),
                "Smartwatch" to listOf("OnePlus Watch 2")
            )
        ),
        BrandCatalogEntry(
            company = "Tecno",
            categories = listOf("Mobile", "Charger"),
            modelsByCategory = mapOf(
                "Mobile" to listOf("Tecno Camon 30", "Tecno Camon 20 Pro", "Tecno Spark 20 Pro+", "Tecno Spark 20", "Tecno Pop 8"),
                "Charger" to listOf("Tecno 33W Fast Charger", "Tecno 45W Adapter")
            )
        ),
        BrandCatalogEntry(
            company = "Infinix",
            categories = listOf("Mobile", "Laptop", "Charger"),
            modelsByCategory = mapOf(
                "Mobile" to listOf("Infinix Note 40 Pro", "Infinix Note 40", "Infinix Hot 40 Pro", "Infinix Smart 8"),
                "Laptop" to listOf("Infinix INBook Y2 Plus", "Infinix INBook X3"),
                "Charger" to listOf("Infinix 45W All-Round FastCharge")
            )
        ),
        BrandCatalogEntry(
            company = "Symphony",
            categories = listOf("Mobile", "Charger"),
            modelsByCategory = mapOf(
                "Mobile" to listOf("Symphony Helio 80", "Symphony Helio 50", "Symphony Z70", "Symphony Innova 30", "Symphony Atom 4"),
                "Charger" to listOf("Symphony 18W Fast Charger")
            )
        ),
        BrandCatalogEntry(
            company = "HP",
            categories = listOf("Laptop", "Monitor", "Charger", "Accessory"),
            modelsByCategory = mapOf(
                "Laptop" to listOf("HP Pavilion 15", "HP 15s Core i5", "HP Victus 15 Gaming", "HP Envy x360", "HP EliteBook 840 G10", "HP ProBook 450"),
                "Monitor" to listOf("HP M22f 22\" FHD IPS", "HP M24f 24\" Frameless IPS", "HP V27ie G5 27\" FHD"),
                "Charger" to listOf("HP 45W Blue Pin Adapter", "HP 65W USB-C Adapter", "HP 150W Victus Adapter"),
                "Accessory" to listOf("HP 150 Wired Mouse", "HP K1500 Keyboard")
            )
        ),
        BrandCatalogEntry(
            company = "Dell",
            categories = listOf("Laptop", "Monitor", "Charger", "Accessory"),
            modelsByCategory = mapOf(
                "Laptop" to listOf("Dell Inspiron 15 3520", "Dell Vostro 3520", "Dell Latitude 5440", "Dell XPS 13", "Dell G15 Gaming"),
                "Monitor" to listOf("Dell E2222H 22\" FHD", "Dell S2421HN 24\" IPS", "Dell P2422H 24\" Pro IPS", "Dell UltraSharp U2723QE 4K"),
                "Charger" to listOf("Dell 65W Round Pin Adapter", "Dell 65W USB-C Charger", "Dell 130W Adapter"),
                "Accessory" to listOf("Dell MS116 Optical Mouse")
            )
        ),
        BrandCatalogEntry(
            company = "Lenovo",
            categories = listOf("Laptop", "Monitor", "Headphone", "Charger"),
            modelsByCategory = mapOf(
                "Laptop" to listOf("Lenovo IdeaPad Slim 3", "Lenovo IdeaPad Slim 5", "Lenovo ThinkPad E14", "Lenovo LOQ 15 Gaming", "Lenovo Yoga 7"),
                "Monitor" to listOf("Lenovo L22i-40 22\" IPS", "Lenovo D24-40 24\" FHD", "Lenovo Legion R25i-30 165Hz"),
                "Headphone" to listOf("Lenovo HE05 Neckband", "Lenovo LP40 Pro TWS"),
                "Charger" to listOf("Lenovo 65W Type-C Adapter", "Lenovo 65W Round Pin")
            )
        ),
        BrandCatalogEntry(
            company = "Asus",
            categories = listOf("Laptop", "Monitor", "Charger", "Accessory"),
            modelsByCategory = mapOf(
                "Laptop" to listOf("Asus VivoBook 15", "Asus ZenBook 14 OLED", "Asus TUF Gaming A15", "Asus ROG Strix G16", "Asus ExpertBook B1"),
                "Monitor" to listOf("Asus VZ22EHE 22\" Eye Care", "Asus VY249HF 24\" 100Hz", "Asus TUF VG249Q3A 180Hz"),
                "Charger" to listOf("Asus 65W Type-C Charger", "Asus 150W TUF Adapter"),
                "Accessory" to listOf("Asus TUF M3 Gaming Mouse")
            )
        ),
        BrandCatalogEntry(
            company = "Acer",
            categories = listOf("Laptop", "Monitor", "Charger"),
            modelsByCategory = mapOf(
                "Laptop" to listOf("Acer Aspire 5", "Acer Aspire Lite", "Acer Nitro V 15", "Acer Swift Go 14"),
                "Monitor" to listOf("Acer EK220Q 22\" 100Hz", "Acer Nitro VG240Y 180Hz"),
                "Charger" to listOf("Acer 65W Adapter", "Acer 135W Nitro Charger")
            )
        ),
        BrandCatalogEntry(
            company = "MSI",
            categories = listOf("Laptop", "Monitor"),
            modelsByCategory = mapOf(
                "Laptop" to listOf("MSI Modern 14", "MSI Thin 15 RTX 4050", "MSI Katana 15 Gaming"),
                "Monitor" to listOf("MSI PRO MP223 22\" 100Hz", "MSI PRO MP243X 24\" IPS", "MSI G244F 24\" 170Hz Gaming")
            )
        ),
        BrandCatalogEntry(
            company = "BenQ",
            categories = listOf("Monitor"),
            modelsByCategory = mapOf(
                "Monitor" to listOf("BenQ GW2283 22\" IPS", "BenQ GW2480 24\" Eye-Care", "BenQ MOBIUZ EX2510S 165Hz")
            )
        ),
        BrandCatalogEntry(
            company = "ViewSonic",
            categories = listOf("Monitor"),
            modelsByCategory = mapOf(
                "Monitor" to listOf("ViewSonic VA2215-H 22\" 100Hz", "ViewSonic VA2432-H 24\" IPS", "ViewSonic VX2428 180Hz")
            )
        ),
        BrandCatalogEntry(
            company = "Sony",
            categories = listOf("TV", "Headphone", "Accessory"),
            modelsByCategory = mapOf(
                "TV" to listOf("Sony Bravia 43\" X75K 4K Google TV", "Sony Bravia 55\" X80L 4K", "Sony Bravia 65\" X90L Mini-LED"),
                "Headphone" to listOf("Sony WH-1000XM5", "Sony WH-CH520", "Sony WF-C500", "Sony MDR-ZX110"),
                "Accessory" to listOf("Sony SRS-XB100 Speaker")
            )
        ),
        BrandCatalogEntry(
            company = "Anker",
            categories = listOf("Headphone", "Charger", "Accessory"),
            modelsByCategory = mapOf(
                "Headphone" to listOf("Soundcore R50i", "Soundcore P20i", "Soundcore Life Q30", "Soundcore Space One"),
                "Charger" to listOf("Anker 20W Nano USB-C", "Anker 30W Nano 3", "Anker 65W GaN Prime", "Anker PowerPort III"),
                "Accessory" to listOf("Anker PowerCore 10000mAh", "Anker PowerLine III USB-C Cable")
            )
        ),
        BrandCatalogEntry(
            company = "Baseus",
            categories = listOf("Headphone", "Charger", "Accessory"),
            modelsByCategory = mapOf(
                "Headphone" to listOf("Baseus Bowie WM02", "Baseus Bowie EZ10", "Baseus Encok D02 Pro"),
                "Charger" to listOf("Baseus 20W Compact Quick Charger", "Baseus 30W GaN5", "Baseus 65W GaN5 Pro"),
                "Accessory" to listOf("Baseus Bipow 10000mAh PowerBank", "Baseus 100W Type-C Cable")
            )
        ),
        BrandCatalogEntry(
            company = "Oraimo",
            categories = listOf("Headphone", "Charger", "Smartwatch", "Accessory"),
            modelsByCategory = mapOf(
                "Headphone" to listOf("Oraimo FreePods 4", "Oraimo FreePods Lite", "Oraimo Shark 4 Neckband", "Oraimo BoomPop 2"),
                "Charger" to listOf("Oraimo AniFast 20W Charger", "Oraimo Firefly 2 Dual USB"),
                "Smartwatch" to listOf("Oraimo Watch 2 Pro", "Oraimo Watch Nova"),
                "Accessory" to listOf("Oraimo Traveler 10000mAh", "Oraimo Slice Link 10000mAh")
            )
        ),
        BrandCatalogEntry(
            company = "JBL",
            categories = listOf("Headphone", "Accessory"),
            modelsByCategory = mapOf(
                "Headphone" to listOf("JBL Tune 510BT", "JBL Tune 720BT", "JBL Wave Beam", "JBL Tune 230NC TWS", "JBL Quantum 100"),
                "Accessory" to listOf("JBL Go 3 Speaker", "JBL Flip 6 Speaker")
            )
        )
    )

    fun brandsForCategory(categoryKey: String): List<BrandCatalogEntry> {
        if (categoryKey.isBlank() || categoryKey == "All" || categoryKey == "Other") return brands
        return brands.filter { categoryKey in it.categories }.ifEmpty { brands }
    }

    fun modelsForCompany(company: String, categoryKey: String): List<String> {
        val brand = brands.firstOrNull { it.company.equals(company.trim(), ignoreCase = true) }
            ?: return emptyList()
        return brand.modelsFor(categoryKey)
    }

    fun inferBrandFromProductName(productName: String, description: String): String {
        val brandPrefix = Regex("Brand:\\s*([^\\n|]+)", RegexOption.IGNORE_CASE).find(description)?.groupValues?.getOrNull(1)?.trim()
        if (!brandPrefix.isNullOrBlank()) {
            val cleaned = brandPrefix.split("Model:").firstOrNull()?.trim().orEmpty()
            if (cleaned.isNotBlank()) return cleaned
        }
        return brands.firstOrNull { productName.contains(it.company, ignoreCase = true) }?.company ?: ""
    }
}
