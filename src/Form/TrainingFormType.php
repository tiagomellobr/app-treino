<?php

namespace App\Form;

use App\Entity\Training;
use App\Entity\TrainingType;
use Symfony\Bridge\Doctrine\Form\Type\EntityType;
use Symfony\Component\Form\AbstractType;
use Symfony\Component\Form\Extension\Core\Type\CheckboxType;
use Symfony\Component\Form\Extension\Core\Type\DateType;
use Symfony\Component\Form\Extension\Core\Type\IntegerType;
use Symfony\Component\Form\Extension\Core\Type\TextareaType;
use Symfony\Component\Form\FormBuilderInterface;
use Symfony\Component\OptionsResolver\OptionsResolver;

class TrainingFormType extends AbstractType
{
    public function buildForm(FormBuilderInterface $builder, array $options): void
    {
        $user = $options['user'];

        $builder
            ->add('date', DateType::class, [
                'label'  => 'Data',
                'widget' => 'single_text',
            ])
            ->add('trainingType', EntityType::class, [
                'label'         => 'Tipo de Treino',
                'class'         => TrainingType::class,
                'choice_label'  => 'name',
                'query_builder' => static fn ($repo) => $repo->createQueryBuilder('t')
                    ->andWhere('t.user = :user')
                    ->setParameter('user', $user)
                    ->orderBy('t.name', 'ASC'),
            ])
            ->add('durationMinutes', IntegerType::class, [
                'label' => 'Duração (minutos)',
                'attr'  => ['min' => 1],
            ])
            ->add('distanceMeters', IntegerType::class, [
                'label'    => 'Distância (metros)',
                'required' => false,
                'attr'     => ['min' => 0],
            ])
            ->add('planned', CheckboxType::class, [
                'label'    => 'Treino planejado (ainda não realizado)',
                'required' => false,
            ])
            ->add('notes', TextareaType::class, [
                'label'    => 'Observações',
                'required' => false,
                'attr'     => ['rows' => 3],
            ]);
    }

    public function configureOptions(OptionsResolver $resolver): void
    {
        $resolver->setDefaults([
            'data_class' => Training::class,
            'user'       => null,
        ]);
    }
}
