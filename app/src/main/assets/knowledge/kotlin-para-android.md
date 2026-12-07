# Kotlin para Android

<!-- fonte: https://developer.android.com/kotlin -->

## Por que Kotlin

O Kotlin é a linguagem recomendada pelo Google para o desenvolvimento Android, que é Kotlin-first desde 2019. As bibliotecas Jetpack mais novas, como o Jetpack Compose, são feitas pensando em Kotlin. A linguagem tem interoperabilidade total com Java: código Kotlin chama código Java e vice-versa no mesmo projeto.

## Segurança contra nulos

No Kotlin, um tipo não aceita null por padrão. Para permitir, o tipo precisa ser declarado como anulável, com uma interrogação, como em String?. O compilador obriga a tratar o caso nulo antes de usar o valor.

O operador de chamada segura ?. só acessa o membro se o valor não for nulo. O operador Elvis ?: fornece um valor alternativo quando a expressão à esquerda é nula. Já o operador !! força o acesso e lança uma NullPointerException se o valor for nulo, por isso deve ser evitado.

## Data classes e sealed classes

Uma data class serve para guardar dados. O compilador gera automaticamente equals, hashCode, toString e copy, o que é útil para estados imutáveis: em vez de alterar o objeto, cria-se uma cópia com o campo alterado.

Uma sealed class ou sealed interface define uma hierarquia fechada: todas as subclasses são conhecidas em tempo de compilação. Com isso, uma expressão when sobre um tipo selado pode ser exaustiva, e o compilador avisa quando um caso novo não é tratado. É uma forma comum de representar estados de tela e resultados.

## Funções de extensão e lambdas

As funções de extensão adicionam funções a um tipo existente sem herdar dele nem alterar o seu código. As funções de ordem superior recebem ou devolvem outras funções, e as lambdas são a forma curta de escrevê-las, muito usadas em callbacks e em operações sobre coleções, como map e filter.

## val, var e inferência de tipos

Uma variável declarada com val não pode ser reatribuída, enquanto uma declarada com var pode. Preferir val ajuda a evitar mudanças inesperadas de estado. O Kotlin também infere o tipo pelo valor atribuído, então nem sempre é preciso escrevê-lo.
