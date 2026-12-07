# Flutter

<!-- fonte: https://docs.flutter.dev -->

## O que é o Flutter

O Flutter é um kit de desenvolvimento de interfaces do Google, de código aberto, para criar apps para Android, iOS, web e desktop a partir de uma única base de código. Os apps são escritos na linguagem Dart.

Em vez de usar os componentes visuais nativos de cada plataforma, o Flutter desenha a própria interface com o seu motor de renderização. Por isso, a aparência é consistente entre as plataformas.

## Widgets

No Flutter, a interface é composta por widgets. Um StatelessWidget não tem estado próprio e depende só da configuração recebida. Um StatefulWidget guarda um estado num objeto State, e a chamada a setState avisa o Flutter de que a interface precisa ser reconstruída.

Os widgets são descrições leves e imutáveis da interface. O Flutter compara a árvore nova com a anterior e atualiza só o que mudou nas camadas internas de elementos e de objetos de renderização.

## Hot reload e compilação

Em modo de depuração, o hot reload injeta o código alterado no app em execução e mantém o estado atual, o que torna o ciclo de desenvolvimento muito rápido. Nas versões de release, o código Dart é compilado antecipadamente para código nativo da máquina.

## Integração com o código nativo

Para acessar APIs da plataforma que o Flutter não expõe, o app usa platform channels. O MethodChannel faz chamadas de método entre o Dart e o código nativo, em Kotlin ou Swift, e o EventChannel transmite fluxos de eventos do nativo para o Dart. O pacote Pigeon gera esse código de comunicação de forma tipada, a partir de uma definição da interface.

## Gerenciamento de estado

O próprio Flutter oferece o setState, o InheritedWidget e o ValueNotifier para gerenciar estado. Para apps maiores, a comunidade usa pacotes como Provider, Riverpod e Bloc. Em todos os casos, a ideia é a mesma: a interface é uma função do estado, e mudar o estado reconstrói a parte da tela que depende dele.
