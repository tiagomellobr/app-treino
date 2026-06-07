<?php

namespace App\DependencyInjection\Compiler;

use Symfony\Component\DependencyInjection\Compiler\CompilerPassInterface;
use Symfony\Component\DependencyInjection\ContainerBuilder;

class TwigPathPriorityPass implements CompilerPassInterface
{
    public function process(ContainerBuilder $container): void
    {
        if (!$container->hasDefinition('twig.loader.native_filesystem')) {
            return;
        }

        $definition = $container->getDefinition('twig.loader.native_filesystem');
        $projectDir = $container->getParameter('kernel.project_dir');
        $appTemplatesDir = $projectDir . '/templates';

        $newCalls = [];
        $prependCall = null;

        foreach ($definition->getMethodCalls() as $call) {
            [$method, $args] = $call;
            if ($method === 'addPath' && isset($args[0]) && $args[0] === $appTemplatesDir) {
                $prependCall = $call;
            } else {
                $newCalls[] = $call;
            }
        }

        if ($prependCall !== null) {
            array_unshift($newCalls, $prependCall);
            $definition->setMethodCalls($newCalls);
        }
    }
}
