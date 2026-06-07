<?php

namespace App\Controller;

use App\Entity\TrainingType;
use App\Form\TrainingTypeFormType;
use App\Repository\TrainingTypeRepository;
use Doctrine\ORM\EntityManagerInterface;
use Symfony\Bundle\FrameworkBundle\Controller\AbstractController;
use Symfony\Component\HttpFoundation\Request;
use Symfony\Component\HttpFoundation\Response;
use Symfony\Component\Routing\Attribute\Route;
use Symfony\Component\Security\Http\Attribute\IsGranted;

#[IsGranted('ROLE_USER')]
#[Route('/training-types', name: 'app_training_type_')]
class TrainingTypeController extends AbstractController
{
    #[Route('', name: 'index')]
    public function index(TrainingTypeRepository $repo): Response
    {
        return $this->render('training_type/index.html.twig', [
            'trainingTypes' => $repo->findByUser($this->getUser()),
        ]);
    }

    #[Route('/new', name: 'new', methods: ['GET', 'POST'])]
    public function new(Request $request, EntityManagerInterface $em): Response
    {
        $trainingType = new TrainingType();
        $form = $this->createForm(TrainingTypeFormType::class, $trainingType);
        $form->handleRequest($request);

        if ($form->isSubmitted() && $form->isValid()) {
            $trainingType->setUser($this->getUser());
            $em->persist($trainingType);
            $em->flush();

            $this->addFlash('success', 'Tipo de treino criado.');
            return $this->redirectToRoute('app_training_type_index');
        }

        return $this->render('training_type/new.html.twig', ['form' => $form]);
    }

    #[Route('/{id}/edit', name: 'edit', methods: ['GET', 'POST'])]
    public function edit(int $id, Request $request, EntityManagerInterface $em, TrainingTypeRepository $repo): Response
    {
        $trainingType = $repo->findOneByUserAndId($this->getUser(), $id);
        if (!$trainingType) {
            throw $this->createNotFoundException();
        }

        $form = $this->createForm(TrainingTypeFormType::class, $trainingType);
        $form->handleRequest($request);

        if ($form->isSubmitted() && $form->isValid()) {
            $em->flush();
            $this->addFlash('success', 'Tipo de treino atualizado.');
            return $this->redirectToRoute('app_training_type_index');
        }

        return $this->render('training_type/edit.html.twig', [
            'form'         => $form,
            'trainingType' => $trainingType,
        ]);
    }

    #[Route('/{id}/delete', name: 'delete', methods: ['POST'])]
    public function delete(int $id, Request $request, EntityManagerInterface $em, TrainingTypeRepository $repo): Response
    {
        $trainingType = $repo->findOneByUserAndId($this->getUser(), $id);
        if (!$trainingType) {
            throw $this->createNotFoundException();
        }

        if ($this->isCsrfTokenValid('delete-training-type-' . $id, $request->request->getString('_token'))) {
            $em->remove($trainingType);
            $em->flush();
            $this->addFlash('success', 'Tipo de treino removido.');
        }

        return $this->redirectToRoute('app_training_type_index');
    }
}
