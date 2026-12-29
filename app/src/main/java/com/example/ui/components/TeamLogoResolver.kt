package com.example.ui.components

object TeamLogoResolver {
    fun getLogoUrl(teamName: String): String {
        val name = teamName.lowercase().trim()
        return when {
            name.contains("السعودية") || name.contains("saudi") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/0/0d/Flag_of_Saudi_Arabia.svg/320px-Flag_of_Saudi_Arabia.svg.png"
                
            name.contains("السنغال") || name.contains("senegal") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/f/fd/Flag_of_Senegal.svg/320px-Flag_of_Senegal.svg.png"
                
            name.contains("الأرجنتين") || name.contains("الارجنتين") || name.contains("argentina") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/1/1a/Flag_of_Argentina.svg/320px-Flag_of_Argentina.svg.png"
                
            name.contains("أيسلندا") || name.contains("ايسلندا") || name.contains("iceland") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/c/ce/Flag_of_Iceland.svg/320px-Flag_of_Iceland.svg.png"
                
            name.contains("العراق") || name.contains("iraq") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/f/f6/Flag_of_Iraq.svg/320px-Flag_of_Iraq.svg.png"
                
            name.contains("فنزويلا") || name.contains("venezuela") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/0/06/Flag_of_Venezuela.svg/320px-Flag_of_Venezuela.svg.png"
                
            name.contains("البرتغال") || name.contains("portugal") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/5/5c/Flag_of_Portugal.svg/320px-Flag_of_Portugal.svg.png"
                
            name.contains("نيجيريا") || name.contains("nigeria") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/7/79/Flag_of_Nigeria.svg/320px-Flag_of_Nigeria.svg.png"
                
            name.contains("إنجلترا") || name.contains("انجلترا") || name.contains("england") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/b/be/Flag_of_England.svg/320px-Flag_of_England.svg.png"
                
            name.contains("كوستاريكا") || name.contains("costa rica") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/f/f2/Flag_of_Costa_Rica.svg/320px-Flag_of_Costa_Rica.svg.png"
                
            name.contains("الكونغو") || name.contains("congo") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/6/6f/Flag_of_the_Democratic_Republic_of_the_Congo.svg/320px-Flag_of_the_Democratic_Republic_of_the_Congo.svg.png"
                
            name.contains("كولومبيا") || name.contains("colombia") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/2/21/Flag_of_Colombia.svg/320px-Flag_of_Colombia.svg.png"
                
            name.contains("تونس") || name.contains("tunisia") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/c/ce/Flag_of_Tunisia.svg/320px-Flag_of_Tunisia.svg.png"
                
            name.contains("الجزائر") || name.contains("algeria") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/7/77/Flag_of_Algeria.svg/320px-Flag_of_Algeria.svg.png"
                
            name.contains("بوليفيا") || name.contains("bolivia") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/4/48/Flag_of_Bolivia.svg/320px-Flag_of_Bolivia.svg.png"
                
            name.contains("كرواتيا") || name.contains("croatia") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/1/1b/Flag_of_Croatia.svg/320px-Flag_of_Croatia.svg.png"
                
            name.contains("أنغولا") || name.contains("angola") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/9/9d/Flag_of_Angola.svg/320px-Flag_of_Angola.svg.png"
                
            name.contains("المريخ") || name.contains("merrikh") -> 
                "https://upload.wikimedia.org/wikipedia/commons/3/36/Al-Merrikh_SC_logo.png"

            name.contains("ريال مدريد") || name.contains("مدريد") || name.contains("madrid") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/5/56/Real_Madrid_CF.svg/320px-Real_Madrid_CF.svg.png"
                
            name.contains("برشلونة") || name.contains("برشلونه") || name.contains("barcelona") || name.contains("barca") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/4/47/FC_Barcelona_%28crest%29.svg/320px-FC_Barcelona_%28crest%29.svg.png"
                
            name.contains("مانشستر سيتي") || name.contains("سيتي") || name.contains("city") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/e/eb/Manchester_City_FC_badge.svg/320px-Manchester_City_FC_badge.svg.png"
                
            name.contains("مانشستر يونايتد") || name.contains("يونايتد") || name.contains("united") || name.contains("utd") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/7/7a/Manchester_United_FC_crest.svg/320px-Manchester_United_FC_crest.svg.png"
                
            name.contains("ليفربول") || name.contains("liverpool") || name.contains("ليفر") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/0/0c/Liverpool_FC.svg/320px-Liverpool_FC.svg.png"
                
            name.contains("أرسنال") || name.contains("ارسنال") || name.contains("arsenal") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/5/53/Arsenal_FC.svg/320px-Arsenal_FC.svg.png"
                
            name.contains("تشيلسي") || name.contains("تشيلسى") || name.contains("chelsea") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/c/cc/Chelsea_FC.svg/320px-Chelsea_FC.svg.png"
                
            name.contains("بايرن") || name.contains("bayern") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/1/1b/FC_Bayern_M%C3%BCnchen_logo_%282017%29.svg/320px-FC_Bayern_M%C3%BCnchen_logo_%282017%29.svg.png"
                
            name.contains("دورتموند") || name.contains("dortmund") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/6/67/Borussia_Dortmund_logo.svg/320px-Borussia_Dortmund_logo.svg.png"
                
            name.contains("الهلال") || name.contains("al hilal") || name.contains("alhilal") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/b/b4/Al_Hilal_Saudi_FC_logo.svg/320px-Al_Hilal_Saudi_FC_logo.svg.png"
                
            name.contains("النصر") || name.contains("al nassr") || name.contains("alnassr") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/a/aa/Al-Nassr_FC_logo.svg/320px-Al-Nassr_FC_logo.svg.png"
                
            name.contains("الاتحاد") || name.contains("إتحاد") || name.contains("ittihad") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/e/e3/Al-Ittihad_Club_%28Jeddah%29_logo.svg/320px-Al-Ittihad_Club_%28Jeddah%29_logo.svg.png"
                
            name.contains("الأهلي السعودي") || name.contains("الاهلي السعودي") || name.contains("أهلي جدة") || name.contains("اهلي جده") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/c/cd/Al_Ahli_Saudi_FC_logo.svg/320px-Al_Ahli_Saudi_FC_logo.svg.png"
                
            name.contains("الأهلي") || name.contains("الاهلي") || name.contains("ahly") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/8/82/Al_Ahly_SC_logo.svg/320px-Al_Ahly_SC_logo.svg.png"
                
            name.contains("الزمالك") || name.contains("زمالك") || name.contains("zamalek") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/0/04/ZamalekSC.png/250px-ZamalekSC.png"
                
            name.contains("باريس") || name.contains("psg") || name.contains("paris") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/a/a7/Paris_Saint-Germain_F.C..svg/320px-Paris_Saint-Germain_F.C..svg.png"
                
            name.contains("يوفنتوس") || name.contains("يوفي") || name.contains("juventus") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/1/15/Juventus_FC_2017_icon_%28black%29.svg/320px-Juventus_FC_2017_icon_%28black%29.svg.png"
                
            name.contains("انتر") || name.contains("إنتر") || name.contains("inter") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/0/05/FC_Internazionale_Milano_2021_Logo.svg/320px-FC_Internazionale_Milano_2021_Logo.svg.png"
                
            name.contains("ميلان") || name.contains("milan") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/d/d0/Logo_of_AC_Milan.svg/320px-Logo_of_AC_Milan.svg.png"
                
            name.contains("اتلتيكو") || name.contains("أتلتيكو") || name.contains("atletico") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/f/f4/Atletico_Madrid_2017_logo.svg/320px-Atletico_Madrid_2017_logo.svg.png"
                
            name.contains("توتنهام") || name.contains("tottenham") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/b/b4/Tottenham_Hotspur.svg/320px-Tottenham_Hotspur.svg.png"
                
            name.contains("نابولي") || name.contains("napoli") -> 
                "https://upload.wikimedia.org/wikipedia/commons/thumb/2/2d/SSC_Neapel.svg/320px-SSC_Neapel.svg.png"
                
            name.contains("روما") || name.contains("roma") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/f/f7/AS_Roma_logo_%282017%29.svg/320px-AS_Roma_logo_%282017%29.svg.png"
                
            name.contains("الشباب") || name.contains("shabab") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/5/5e/Al-Shabab_FC_%28Riyadh%29_logo.svg/320px-Al-Shabab_FC_%28Riyadh%29_logo.svg.png"
                
            name.contains("بيراميدز") || name.contains("pyramids") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/1/1d/Pyramids_FC_logo.svg/320px-Pyramids_FC_logo.svg.png"
                
            name.contains("الرجاء") || name.contains("raja") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/a/a2/RCA_Logo.svg/320px-RCA_Logo.svg.png"
                
            name.contains("الوداد") || name.contains("wydad") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/0/04/Wydad_Athletic_Club_logo.svg/320px-Wydad_Athletic_Club_logo.svg.png"
                
            name.contains("الترجي") || name.contains("esperance") -> 
                "https://upload.wikimedia.org/wikipedia/en/thumb/c/ca/Esp%C3%A9rance_Sportive_de_Tunis.svg/320px-Esp%C3%A9rance_Sportive_de_Tunis.svg.png"
                
            // Common default placeholders for generic names (using direct stable high quality transparent balls or crests)
            else -> ""
        }
    }
}
