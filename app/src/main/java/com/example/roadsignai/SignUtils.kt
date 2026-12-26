package com.example.roadsignai

import androidx.compose.ui.graphics.Color

enum class SignCategory {
    PRIORITY, FORBIDDING, WARNING, MANDATORY, INFO, UNKNOWN
}

fun categoryOf(label: String): SignCategory = when {
    label.startsWith("prio_") -> SignCategory.PRIORITY
    label.startsWith("forb_") -> SignCategory.FORBIDDING
    label.startsWith("warn_") -> SignCategory.WARNING
    label.startsWith("mand_") -> SignCategory.MANDATORY
    label.startsWith("info_") -> SignCategory.INFO

    // Норвежские/дополнительные классы из нового датасета
    label.startsWith("A-") -> SignCategory.WARNING     // предупреждающие треугольники
    label.startsWith("B-") -> SignCategory.FORBIDDING  // запрещающие/приоритет
    label.startsWith("C-") -> SignCategory.MANDATORY   // предписывающие
    label.startsWith("D-") -> SignCategory.INFO        // информационные
    label.startsWith("F-") -> SignCategory.INFO        // направление
    label.startsWith("G-") -> SignCategory.INFO        // маршрут
    label.startsWith("P-") -> SignCategory.INFO        // парковка/сервис

    else -> SignCategory.UNKNOWN
}

fun colorOf(category: SignCategory): Color = when (category) {
    SignCategory.PRIORITY   -> Color(0xFF9C27B0)
    SignCategory.FORBIDDING -> Color(0xFFFF3B30)
    SignCategory.WARNING    -> Color(0xFFFFC107)
    SignCategory.MANDATORY  -> Color(0xFF2196F3)
    SignCategory.INFO       -> Color(0xFF4CAF50)
    SignCategory.UNKNOWN    -> Color(0xFF9E9E9E)
}

fun colorOfLabel(label: String): Color = colorOf(categoryOf(label))

fun categoryName(category: SignCategory, isRussian: Boolean): String = when (category) {
    SignCategory.PRIORITY   -> if (isRussian) "Приоритет" else "Priority"
    SignCategory.FORBIDDING -> if (isRussian) "Запрещающий" else "Forbidding"
    SignCategory.WARNING    -> if (isRussian) "Предупреждающий" else "Warning"
    SignCategory.MANDATORY  -> if (isRussian) "Предписывающий" else "Mandatory"
    SignCategory.INFO       -> if (isRussian) "Информационный" else "Info"
    SignCategory.UNKNOWN    -> if (isRussian) "Другое" else "Other"
}

fun speedLimitOf(label: String): Int? {
    val regex = Regex("forb_speed_over_(\\d+)")
    return regex.find(label)?.groupValues?.getOrNull(1)?.toIntOrNull()
}

fun signDescription(label: String, isRussian: Boolean): String {
    speedLimitOf(label)?.let {
        return if (isRussian)
            "Ограничение скорости $it — запрещает движение быстрее $it км/ч."
        else
            "Speed limit $it — prohibits driving faster than $it km/h."
    }

    return if (isRussian) {
        when (label) {
            "prio_give_way" -> "Уступите дорогу — уступите транспортным средствам на пересекаемой дороге."
            "prio_stop" -> "Движение без остановки запрещено — обязательна полная остановка перед стоп-линией."
            "prio_priority_road" -> "Главная дорога — преимущество на перекрёстках."
            "forb_no_entry" -> "Въезд запрещен — движение в данном направлении запрещено."
            "forb_no_parking" -> "Стоянка запрещена — остановка разрешена, стоянка нет."
            "forb_no_stopping" -> "Остановка запрещена — нельзя даже кратковременно останавливаться."
            "forb_overtake_car" -> "Обгон легковым запрещён."
            "forb_overtake_trucks" -> "Обгон грузовым запрещён."
            "forb_trucks" -> "Движение грузовых автомобилей запрещено."
            "forb_turn_left" -> "Поворот налево запрещён."
            "forb_turn_right" -> "Поворот направо запрещён."
            "forb_u_turn" -> "Разворот запрещён."
            "info_crosswalk" -> "Пешеходный переход — место перехода проезжей части."
            "info_highway" -> "Автомагистраль — дорога с особым режимом движения."
            "info_one_way" -> "Одностороннее движение."
            "info_parking" -> "Парковка — место для стоянки."
            "info_bus_station" -> "Место остановки автобуса."
            "info_taxi_parking" -> "Стоянка такси."
            "warn_children" -> "Дети — участок дороги, где возможны дети."
            "warn_construction" -> "Дорожные работы."
            "warn_crosswalk" -> "Пешеходный переход впереди."
            "warn_cyclists" -> "Пересечение с велосипедной дорожкой."
            "warn_hump" -> "Искусственная неровность (лежачий полицейский)."
            "warn_traffic_light" -> "Светофорное регулирование впереди."
            "warn_tram" -> "Трамвайное движение."
            "warn_two_way_traffic" -> "Двустороннее движение."
            "warn_wild_animals" -> "Дикие животные."
            "warn_domestic_animals" -> "Домашние животные."
            "warn_slippery_road" -> "Скользкая дорога."
            "warn_poor_road_surface" -> "Неровная дорога."
            "warn_other_dangers" -> "Прочие опасности."
            "warn_roundabout" -> "Круговое движение."
            "mand_bike_lane" -> "Велосипедная дорожка."
            "mand_go_left" -> "Движение налево."
            "mand_go_right" -> "Движение направо."
            "mand_go_straight" -> "Движение прямо."
            "mand_go_left_right" -> "Движение налево и направо."
            "mand_go_straight_left" -> "Движение прямо и налево."
            "mand_go_straight_right" -> "Движение прямо и направо."
            "mand_pass_left" -> "Объезд препятствия слева."
            "mand_pass_right" -> "Объезд препятствия справа."
            "mand_pass_left_right" -> "Объезд препятствия слева и справа."
            "mand_roundabout" -> "Круговое движение (предписывающий знак)."
            "forb_ahead" -> "Движение прямо запрещено."
            "forb_left" -> "Поворот налево запрещен."
            "forb_overtake" -> "Обгон запрещен."
            "forb_right" -> "Поворот направо запрещен."
            "forb_stopping" -> "Остановка запрещена — нельзя даже кратковременно останавливаться."
            "info_one_way_traffic" -> "Одностороннее движение."
            "mand_left" -> "Движение налево."
            "mand_left_right" -> "Движение налево и направо."
            "mand_right" -> "Движение направо."
            "mand_straigh_left" -> "Движение прямо и налево."
            "mand_straight" -> "Движение прямо."
            "mand_straight_right" -> "Движение прямо и направо."
            "warn_speed_bumper" -> "Искусственная неровность (лежачий полицейский)."
            else -> "Дорожный знак."
        }
    } else {
        when (label) {
            "prio_give_way" -> "Give way — yield to traffic on the intersecting road."
            "prio_stop" -> "Stop — full stop before the stop line is required."
            "prio_priority_road" -> "Priority road — you have priority at intersections."
            "forb_no_entry" -> "No entry — traffic in this direction is prohibited."
            "forb_no_parking" -> "No parking — stopping allowed, parking prohibited."
            "forb_no_stopping" -> "No stopping — even brief stops are prohibited."
            "forb_overtake_car" -> "Overtaking by cars prohibited."
            "forb_overtake_trucks" -> "Overtaking by trucks prohibited."
            "forb_trucks" -> "Trucks prohibited."
            "forb_turn_left" -> "No left turn."
            "forb_turn_right" -> "No right turn."
            "forb_u_turn" -> "No U-turn."
            "info_crosswalk" -> "Pedestrian crossing."
            "info_highway" -> "Highway / motorway."
            "info_one_way" -> "One-way traffic."
            "info_parking" -> "Parking."
            "warn_children" -> "Children — watch out for children on the road."
            "warn_construction" -> "Road works ahead."
            "warn_crosswalk" -> "Pedestrian crossing ahead."
            "warn_cyclists" -> "Cyclists crossing."
            "warn_hump" -> "Speed bump."
            "warn_traffic_light" -> "Traffic lights ahead."
            "warn_tram" -> "Tram crossing."
            "warn_two_way_traffic" -> "Two-way traffic."
            "warn_wild_animals" -> "Wild animals."
            "warn_slippery_road" -> "Slippery road."
            "mand_bike_lane" -> "Bicycle lane."
            "mand_go_left" -> "Turn left."
            "mand_go_right" -> "Turn right."
            "mand_go_straight" -> "Go straight."
            "mand_roundabout" -> "Roundabout."
            else -> "Road sign."
        }
    }
}