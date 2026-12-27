package com.example.ridego.feature.auth.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ridego.ui.theme.BorderColor
import com.example.ridego.ui.theme.LabelColor


@Composable
fun RegularTextFiled(
    content: String,
    onTextChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    placeHolder: String,
    isPassword: Boolean = false,
    keyBoardType: KeyboardType,
    errorMessage: String? = null,
    isLast: Boolean = false,
    ) {
    var passwordVisible by remember {mutableStateOf(false)}

    OutlinedTextField(
        value = content,
        onValueChange = onTextChange,
        isError = errorMessage != null,
        placeholder = { Text(text = placeHolder) },
        singleLine = true,
        label = {Text(label)},
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null
            )
        },
        trailingIcon = {
            if(isPassword){
                TextButton(onClick = { passwordVisible = !passwordVisible }) {
                    Text(text = if (passwordVisible) "Ẩn" else "Hiện", color = LabelColor)
                }
            }
        },

        supportingText = errorMessage?.let { message ->
            {
                Text(
                    text = message,
                    color = Color.Red
                )
            }
        },

        colors = OutlinedTextFieldDefaults.colors(
            focusedLabelColor = LabelColor,
            unfocusedLabelColor = Color.Gray,
            errorLabelColor = Color.Red ,

            focusedBorderColor = BorderColor,
            unfocusedBorderColor = Color.Gray,
            errorBorderColor = Color.Red
        ),

        keyboardOptions = KeyboardOptions(
            keyboardType = keyBoardType,
            imeAction = if(!isLast){ImeAction.Next} else {ImeAction.Done}
        ),
        visualTransformation = if (isPassword && !passwordVisible) {
            PasswordVisualTransformation(mask = '*')
        } else {
            VisualTransformation.None
        },

        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))

    )
}