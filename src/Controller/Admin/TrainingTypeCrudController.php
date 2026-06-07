<?php

namespace App\Controller\Admin;

use App\Entity\TrainingType;
use EasyCorp\Bundle\EasyAdminBundle\Config\Crud;
use EasyCorp\Bundle\EasyAdminBundle\Config\Filters;
use EasyCorp\Bundle\EasyAdminBundle\Controller\AbstractCrudController;
use EasyCorp\Bundle\EasyAdminBundle\Field\AssociationField;
use EasyCorp\Bundle\EasyAdminBundle\Field\ColorField;
use EasyCorp\Bundle\EasyAdminBundle\Field\NumberField;
use EasyCorp\Bundle\EasyAdminBundle\Field\TextareaField;
use EasyCorp\Bundle\EasyAdminBundle\Field\TextField;
use EasyCorp\Bundle\EasyAdminBundle\Filter\EntityFilter;

class TrainingTypeCrudController extends AbstractCrudController
{
    public static function getEntityFqcn(): string
    {
        return TrainingType::class;
    }

    public function configureCrud(Crud $crud): Crud
    {
        return $crud
            ->setEntityLabelInSingular('Tipo de Treino')
            ->setEntityLabelInPlural('Tipos de Treino')
            ->setDefaultSort(['name' => 'ASC']);
    }

    public function configureFields(string $pageName): iterable
    {
        yield AssociationField::new('user', 'Usuário')
            ->setFormTypeOption('choice_label', 'email')
            ->formatValue(static fn ($v) => $v?->getName() ?? $v?->getEmail());
        yield TextField::new('name', 'Nome');
        yield ColorField::new('color', 'Cor');
        yield NumberField::new('intensityFactor', 'IF')
            ->setHelp('TSS = (min × IF²) / 60 × 100')
            ->setNumDecimals(2);
        yield TextareaField::new('description', 'Descrição')
            ->hideOnIndex();
    }

    public function configureFilters(Filters $filters): Filters
    {
        return $filters
            ->add(EntityFilter::new('user', 'Usuário'));
    }
}
