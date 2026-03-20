package com.example.a2048clone

import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.GridLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import kotlin.math.abs
import androidx.core.content.edit

class MainActivity : AppCompatActivity() {

    private lateinit var gameGrid: GridLayout
    private lateinit var scoreText: TextView
    private lateinit var highScoreText: TextView
    private lateinit var soundManager: SoundManager  // Add this

    // Game state
    private var board = Array(4) { IntArray(4) }
    private var score = 0
    private var highScore = 0
    private var previousBoard: Array<IntArray>? = null
    private var previousScore = 0
    private var hasWon = false

    // Tile views
    private val tileViews = mutableListOf<TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        soundManager = SoundManager(this)
        gameGrid = findViewById(R.id.gameGrid)
        scoreText = findViewById(R.id.scoreValue)
        highScoreText = findViewById(R.id.highScoreValue)
        setupGrid()
        setupSwipeListener()
        loadHighScore()
        findViewById<Button>(R.id.newGameButton).setOnClickListener {
            newGame()
        }
        findViewById<Button>(R.id.undoButton).setOnClickListener {
            undo()
        }
        findViewById<Button>(R.id.instructionsButton).setOnClickListener {
            showInstructions()
        }
        // Optional: Add mute button to your layout
        findViewById<Button>(R.id.muteButton).setOnClickListener {
            val isMuted = soundManager.toggleMute()
            // Update button icon/text based on mute state
            (it as Button).text = if (isMuted) "🔇" else "🔊"
        }

        // Load saved game or start new
        if (!loadGameState()) {
            newGame()
        }
    }

    private fun setupGrid() {
        // Clear any existing views
        gameGrid.removeAllViews()
        tileViews.clear()

        // Get screen width to calculate tile size
        val displayMetrics = resources.displayMetrics
        val screenWidth = displayMetrics.widthPixels
        val padding = resources.getDimensionPixelSize(R.dimen.grid_padding) // You can define this
        val tileSize = (screenWidth - 2 * padding) / 4 - 16 // Adjust for margins

        // Create 16 tiles (4x4)
        for (i in 0 until 16) {
            val tileView = layoutInflater.inflate(R.layout.tile_item, gameGrid, false) as TextView
            tileView.id = View.generateViewId()

            // Set layout params to make tiles square
            val params = GridLayout.LayoutParams().apply {
                width = tileSize
                height = tileSize
                columnSpec = GridLayout.spec(i % 4)
                rowSpec = GridLayout.spec(i / 4)
                setMargins(4, 4, 4, 4)
            }
            tileView.layoutParams = params

            gameGrid.addView(tileView)
            tileViews.add(tileView)
        }
    }

    private fun setupSwipeListener() {
        val gestureDetector =
            GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {

                // REQUIRED: Must return true for the detector to track the gesture
                override fun onDown(e: MotionEvent): Boolean = true

                override fun onFling(
                    e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float
                ): Boolean {
                    // Null check for e1 to fix red underline
                    if (e1 == null) return false

                    val deltaX = e2.x - e1.x
                    val deltaY = e2.y - e1.y

                    return if (abs(deltaX) > abs(deltaY)) {
                        // Horizontal swipe
                        if (abs(deltaX) > SWIPE_THRESHOLD && abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                            if (deltaX > 0) move(Direction.RIGHT) else move(Direction.LEFT)
                            true
                        } else false
                    } else {
                        // Vertical swipe
                        if (abs(deltaY) > SWIPE_THRESHOLD && abs(velocityY) > SWIPE_VELOCITY_THRESHOLD) {
                            if (deltaY > 0) move(Direction.DOWN) else move(Direction.UP)
                            true
                        } else false
                    }
                }
            })

        gameGrid.setOnTouchListener { v, event ->
            // Handle performClick to satisfy accessibility requirements
            if (event.action == MotionEvent.ACTION_UP) {
                v.performClick()
            }
            // Pass the event to the gesture detector
            gestureDetector.onTouchEvent(event)

        }
    }

    private fun move(direction: Direction) {
        // Save state for undo BEFORE moving
        savePreviousState()

        // Track if we had any merges
        var hadMerge = false
        val oldBoard = Array(4) { i -> board[i].copyOf() }

        // Process move based on direction
        val moved = when (direction) {
            Direction.LEFT -> {
                val result = moveLeft()
                // Check if any merges happened
                hadMerge = checkForMerges(oldBoard, board)
                result
            }

            Direction.RIGHT -> {
                val result = moveRight()
                hadMerge = checkForMerges(oldBoard, board)
                result
            }

            Direction.UP -> {
                val result = moveUp()
                hadMerge = checkForMerges(oldBoard, board)
                result
            }

            Direction.DOWN -> {
                val result = moveDown()
                hadMerge = checkForMerges(oldBoard, board)
                result
            }
        }

        if (moved) {
            // Play appropriate sound
            if (hadMerge) {
                soundManager.playMergeSound()  // Play merge sound if tiles merged
            } else {
                soundManager.playMoveSound()   // Play move sound if just shifting
            }

            spawnNewTile()
            updateUI()
            checkGameState()
        }
    }

    // Helper function to check if any merges happened
    private fun checkForMerges(oldBoard: Array<IntArray>, newBoard: Array<IntArray>): Boolean {
        // Count total value on board before and after
        var oldSum = 0
        var newSum = 0

        for (i in 0 until 4) {
            for (j in 0 until 4) {
                oldSum += oldBoard[i][j]
                newSum += newBoard[i][j]
            }
        }

        // If new sum is greater than old sum, merges happened (since we add merged values to score)
        return newSum > oldSum
    }

    enum class Direction {
        LEFT, RIGHT, UP, DOWN
    }

    private fun moveLeft(): Boolean {
        var moved = false
        for (row in 0 until 4) {
            val originalRow = board[row].copyOf()

            // Step 1: Remove zeros
            val nonZero = board[row].filter { it != 0 }.toMutableList()

            // Step 2: Merge adjacent equal numbers
            var col = 0
            while (col < nonZero.size - 1) {
                if (nonZero[col] == nonZero[col + 1]) {
                    nonZero[col] = nonZero[col] * 2
                    score += nonZero[col]
                    nonZero.removeAt(col + 1)
                    moved = true
                }
                col++
            }

            // Step 3: Pad with zeros
            val newRow = nonZero.toMutableList()
            while (newRow.size < 4) {
                newRow.add(0)
            }

            // Check if row changed
            if (!originalRow.contentEquals(newRow.toIntArray())) {
                moved = true
            }

            board[row] = newRow.toIntArray()
        }
        return moved
    }

    // For other directions, either implement similar logic OR
    // use the rotate trick:
    private fun moveRight(): Boolean {
        // Reverse each row, move left, reverse back
        for (row in 0 until 4) {
            board[row] = board[row].reversedArray()
        }
        val moved = moveLeft()
        for (row in 0 until 4) {
            board[row] = board[row].reversedArray()
        }
        return moved
    }

    private fun moveUp(): Boolean {
        rotateBoardCounterClockwise()
        val moved = moveLeft()
        rotateBoardClockwise()
        return moved
    }

    private fun moveDown(): Boolean {
        rotateBoardClockwise()
        val moved = moveLeft()
        rotateBoardCounterClockwise()
        return moved
    }

    private fun rotateBoardClockwise() {
        val rotated = Array(4) { IntArray(4) }
        for (i in 0 until 4) {
            for (j in 0 until 4) {
                rotated[j][3 - i] = board[i][j]
            }
        }
        board = rotated
    }

    private fun rotateBoardCounterClockwise() {
        val rotated = Array(4) { IntArray(4) }
        for (i in 0 until 4) {
            for (j in 0 until 4) {
                rotated[3 - j][i] = board[i][j]
            }
        }
        board = rotated
    }

    private fun spawnNewTile() {
        val emptyCells = mutableListOf<Pair<Int, Int>>()
        for (i in 0 until 4) {
            for (j in 0 until 4) {
                if (board[i][j] == 0) {
                    emptyCells.add(Pair(i, j))
                }
            }
        }

        if (emptyCells.isNotEmpty()) {
            val (row, col) = emptyCells.shuffled().first()
            // 90% chance for 2, 10% chance for 4
            board[row][col] = if (Math.random() < 0.9) 2 else 4
        }
    }

    // In your updateUI function, add subtle animations
    private fun updateUI() {
        scoreText.text = score.toString()
        highScoreText.text = highScore.toString()

        for (i in 0 until 4) {
            for (j in 0 until 4) {
                val value = board[i][j]
                val tile = tileViews[i * 4 + j]
                tile.text = if (value == 0) "" else value.toString()
                tile.setBackgroundColor(getTileColor(value))
                tile.setTextColor(getTileTextColor(value))
            }
        }
        saveGameState() // Auto-save after every move
    }

    private fun getTileColor(value: Int): Int = when (value) {
        0 -> "#CDC1B4".toColorInt()
        2 -> "#EEE4DA".toColorInt()
        4 -> "#EDE0C8".toColorInt()
        8 -> "#F2B179".toColorInt()
        16 -> "#F59563".toColorInt()
        32 -> "#F67C5F".toColorInt()
        64 -> "#F65E3B".toColorInt()
        128 -> "#EDCF72".toColorInt()
        256 -> "#EDCC61".toColorInt()
        512 -> "#EDC850".toColorInt()
        1024 -> "#EDC53F".toColorInt()
        2048 -> "#EDC22E".toColorInt()
        else -> "#3C3A32".toColorInt()
    }


    private fun getTileTextColor(value: Int): Int {
        return when (value) {
            2, 4 -> "#776E65".toColorInt()  // Dark Gray text for light tiles
            else -> "#F9F6F2".toColorInt()  // White/Off-white text for darker tiles
        }
    }

    override fun onPause() {
        super.onPause()
        saveGameState()
    }

    private fun checkGameState() {
        // Check win -but player hasn't won yet
        if (!hasWon) {
            for (row in board) {
                if (row.contains(2048)) {
                    hasWon = true
                    showWinDialog()
                    return
                }
            }
        }

        // Check game over
        if (isGameOver()) {
            showGameOverDialog()
        }
    }

    private fun isGameOver(): Boolean {
        // Check for empty cells
        for (i in 0 until 4) {
            for (j in 0 until 4) {
                if (board[i][j] == 0) return false
            }
        }

        // Check for possible merges horizontally and vertically
        for (i in 0 until 4) {
            for (j in 0 until 4) {
                val current = board[i][j]
                // Check right
                if (j < 3 && board[i][j + 1] == current) return false
                // Check down
                if (i < 3 && board[i + 1][j] == current) return false
            }
        }

        return true
    }

    private fun savePreviousState() {
        previousBoard = Array(4) { i -> board[i].copyOf() }
        previousScore = score
    }

    fun undo() {
        if (previousBoard != null) {
            board = Array(4) { i -> previousBoard!![i].copyOf() }
            score = previousScore
            updateUI()
            previousBoard = null
        }
    }

    private fun loadHighScore() {
        val prefs = getSharedPreferences("game_state", MODE_PRIVATE)
        highScore = prefs.getInt("high_score", 0)
        highScoreText.text = highScore.toString()
    }

    private fun newGame() {
        board = Array(4) { IntArray(4) }
        score = 0
        hasWon = false
        previousBoard = null
        previousScore = 0
        spawnNewTile()
        spawnNewTile()
        updateUI()
        soundManager.playNewGameSound()  // Play new game sound
    }

    private fun saveGameState() {
        val prefs = getSharedPreferences("game_state", MODE_PRIVATE)
        prefs.edit {

            // Flatten board for storage
            val flatBoard = board.flatMap { it.asIterable() }.joinToString(",")
            putString("board", flatBoard)
            putInt("score", score)
            putInt("high_score", highScore)
            putBoolean("has_won", hasWon)
        }
    }

    private fun showInstructions() {
        // Create a custom view for instructions with better formatting
        val instructionsView = layoutInflater.inflate(R.layout.dialog_instructions, null)

        AlertDialog.Builder(this).setTitle("How to Play 2048").setView(instructionsView)
            .setPositiveButton("Got it!") { dialog, _ ->
                dialog.dismiss()
                // Optional: Play a sound when closing instructions
                soundManager.playMoveSound()
            }.show()
    }

    private fun loadGameState(): Boolean {
        val prefs = getSharedPreferences("game_state", MODE_PRIVATE)
        val boardString = prefs.getString("board", null) ?: return false

        return runCatching {
            val values = boardString.split(",").map { it.toInt() }
            for (i in 0 until 4) {
                for (j in 0 until 4) {
                    board[i][j] = values[i * 4 + j]
                }
            }
            score = prefs.getInt("score", 0)
            highScore = prefs.getInt("high_score", 0)
            hasWon = prefs.getBoolean("has_won", false)
            updateUI()
            true
        }.getOrDefault(false)
    }


    private fun showGameOverDialog() {
        soundManager.playGameOverSound()
        AlertDialog.Builder(this).setTitle("Game Over")
            .setMessage("Score: $score\nBest: $highScore")
            .setPositiveButton("New Game") { _, _ -> newGame() }.show()
    }

    override fun onDestroy() {
        super.onDestroy()
        soundManager.release()
    }

    private fun showWinDialog() {
        soundManager.playWinSound()
        AlertDialog.Builder(this).setTitle("You Win!")
            .setMessage("You reached 2048!\nScore: $score\nBest: $highScore")
            .setPositiveButton("Continue") { _, _ ->

            }.setNegativeButton("New Game") { _, _ ->
                newGame()
            }.setCancelable(false).show()
    }

    // Optional: Add a way to reset win flag if 2048 tile is destroyed
// (if you merge it into 4096, then technically you don't have 2048 anymore)
    private fun checkFor2048Tile(): Boolean {
        for (row in board) {
            for (cell in row) {
                if (cell == 2048) return true
            }
        }
        return false
    }

    // You could call this after every move to reset win flag if 2048 is gone
// But this is optional - depends on how you want the game to behave
    private fun updateWinFlag() {      //don't remove we can add this later
        if (!checkFor2048Tile()) {
            hasWon = false
        }
    }

    companion object {
        private const val SWIPE_THRESHOLD = 100
        private const val SWIPE_VELOCITY_THRESHOLD = 100
    }

}