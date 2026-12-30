package com.jlindemann.science.model

import android.content.Context
import com.jlindemann.science.R

object AchievementModel {
    fun getList(context: Context, achievements: ArrayList<Achievement>) {
        //Mathematical:
        val achievement1 = Achievement(1, "It's a start!", R.string.achievement_name_1, R.string.achievement_goal_1, 0, 10)
        achievement1.loadProgress(context)
        achievements.add(achievement1)

        val achievement2 = Achievement(2, "Chemical Junior Certified!", R.string.achievement_name_2, R.string.achievement_goal_2, 0, 100)
        achievement2.loadProgress(context)
        achievements.add(achievement2)

        val achievement3= Achievement(3, "Chemical Professional Certified!", R.string.achievement_name_3, R.string.achievement_goal_3, 0, 1000)
        achievement3.loadProgress(context)
        achievements.add(achievement3)

        val achievement4= Achievement(4, "Chemical Obsession Certified!", R.string.achievement_name_4, R.string.achievement_goal_4, 0, 10000)
        achievement4.loadProgress(context)
        achievements.add(achievement4)

        val achievement5= Achievement(5, "Master of Table Manners!", R.string.achievement_name_5, R.string.achievement_goal_5, 0, 1000)
        achievement5.loadProgress(context)
        achievements.add(achievement5)

        val achievement6= Achievement(6, "Starting to get a hang of stuff!", R.string.achievement_name_6, R.string.achievement_goal_6, 0, 50)
        achievement6.loadProgress(context)
        achievements.add(achievement6)

        val achievement7= Achievement(7, "Element of Surprise!", R.string.achievement_name_7, R.string.achievement_goal_7, 0, 1)
        achievement7.loadProgress(context)
        achievements.add(achievement7)

        val achievement8= Achievement(8, "Your own search engine", R.string.achievement_name_8, R.string.achievement_goal_8, 0, 1000)
        achievement8.loadProgress(context)
        achievements.add(achievement8)

        //Flashcards Achievements
        val flashAchievement1 = Achievement(101001, "Perfect Game", R.string.achievement_name_101001, R.string.achievement_goal_101001, 0, 1)
        flashAchievement1.loadProgress(context)
        achievements.add(flashAchievement1)

        val flashAchievement2 = Achievement(101002, "Quiz Enthusiast", R.string.achievement_name_101002, R.string.achievement_goal_101002, 0, 10)
        flashAchievement2.loadProgress(context)
        achievements.add(flashAchievement2)

        val flashAchievement3 = Achievement(101003, "Quiz Master", R.string.achievement_name_101003, R.string.achievement_goal_101003, 0, 100)
        flashAchievement3.loadProgress(context)
        achievements.add(flashAchievement3)

        val flashAchievement4 = Achievement(101004, "Getting the hang of it", R.string.achievement_name_101004, R.string.achievement_goal_101004, 0, 500)
        flashAchievement4.loadProgress(context)
        achievements.add(flashAchievement4)
    }
}