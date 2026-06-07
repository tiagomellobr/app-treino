<?php

namespace App\Form;

use App\Entity\TrainingType;
use Symfony\Component\Form\AbstractType;
use Symfony\Component\Form\Extension\Core\Type\ColorType;
use Symfony\Component\Form\Extension\Core\Type\NumberType;
use Symfony\Component\Form\Extension\Core\Type\TextareaType;
use Symfony\Component\Form\Extension\Core\Type\TextType;
use Symfony\Component\Form\FormBuilderInterface;
use Symfony\Component\OptionsResolver\OptionsResolver;

class TrainingTypeFormType extends AbstractType
{
    public function buildForm(FormBuilderInterface $builder, array $options): void
    {
        $builder
            ->add('name', TextType::class, [
                'label' => 'Nome',
            ])
            ->add('description', TextareaType::class, [
                'label' => 'Descrição',
                'required' => false,
                'attr' => ['rows' => 3],
            ])
            ->add('color', ColorType::class, [
                'label' => 'Cor',
            ])
            ->add('intensityFactor', NumberType::class, [
                'label' => 'Fator de Intensidade (IF)',
                'html5' => true,
                'attr' => ['step' => '0.05', 'min' => '0.50', 'max' => '1.50'],
                'help' => 'Intervalo: 0.50 (recuperação) a 1.50 (anaeróbico). TSS = (min × IF²) / 60 × 100',
            ]);
    }

    public function configureOptions(OptionsResolver $resolver): void
    {
        $resolver->setDefaults([
            'data_class' => TrainingType::class,
        ]);
    }
}
